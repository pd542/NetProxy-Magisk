package module

import (
	"encoding/json/jsontext"
	json "encoding/json/v2"
	"testing"

	moduleconfig "github.com/Fanju6/NetProxy-Magisk/src/native/netproxy/internal/config"
)

func mustNode(t *testing.T, tag, nodeType string) jsontext.Value {
	t.Helper()
	content, err := json.Marshal(map[string]any{
		"type": nodeType, "tag": tag, "server": "example.com", "server_port": 443,
	})
	if err != nil {
		t.Fatal(err)
	}
	return jsontext.Value(content)
}

func mustNative(t *testing.T, tag, nodeType string) jsontext.Value {
	t.Helper()
	var content []byte
	var err error
	switch nodeType {
	case "selector":
		content, err = json.Marshal(map[string]any{
			"type": "selector", "tag": tag, "outbounds": []string{"Auto"},
			"use_all_providers": true, "default": "Auto",
		})
	case "urltest":
		content, err = json.Marshal(map[string]any{
			"type": "urltest", "tag": tag, "use_all_providers": true,
		})
	case "direct":
		content, err = json.Marshal(map[string]any{"type": "direct", "tag": tag})
	default:
		t.Fatalf("未知原生类型 %s", nodeType)
	}
	if err != nil {
		t.Fatal(err)
	}
	return jsontext.Value(content)
}

// parseOutbounds 把生成结果还原为可断言的 map。
func parseOutbounds(t *testing.T, entries []jsontext.Value) []map[string]any {
	t.Helper()
	result := make([]map[string]any, 0, len(entries))
	for _, entry := range entries {
		var item map[string]any
		if err := json.Unmarshal(entry, &item); err != nil {
			t.Fatalf("出站定义无效: %v", err)
		}
		result = append(result, item)
	}
	return result
}

func TestChainOutboundsSerializeDetour(t *testing.T) {
	nodes := map[string]jsontext.Value{
		"A": mustNode(t, "A", "shadowsocks"),
		"B": mustNode(t, "B", "trojan"),
		"C": mustNode(t, "C", "vless"),
	}
	entries, entry, err := chainOutbounds("home", []string{"A", "B", "C"}, nodes)
	if err != nil {
		t.Fatal(err)
	}
	if entry != chainTagPrefix+"home/0" {
		t.Fatalf("入口标签应为首跳出站，实际 %s", entry)
	}
	outbounds := parseOutbounds(t, entries)
	if len(outbounds) != 3 {
		t.Fatalf("应为三跳生成三个出站，实际 %d", len(outbounds))
	}
	byTag := make(map[string]map[string]any, len(outbounds))
	for _, item := range outbounds {
		byTag[item["tag"].(string)] = item
	}
	// 第一跳 detour 指向第二跳，第二跳 detour 指向第三跳，第三跳不带上游。
	if got := byTag[chainTagPrefix+"home/0"]["detour"]; got != chainTagPrefix+"home/1" {
		t.Fatalf("第一跳 detour 错误: %v", got)
	}
	if got := byTag[chainTagPrefix+"home/1"]["detour"]; got != chainTagPrefix+"home/2" {
		t.Fatalf("第二跳 detour 错误: %v", got)
	}
	if _, ok := byTag[chainTagPrefix+"home/2"]["detour"]; ok {
		t.Fatal("末跳不应携带 detour")
	}
	// 克隆必须保留原始协议字段。
	if byTag[chainTagPrefix+"home/0"]["type"] != "shadowsocks" {
		t.Fatalf("协议字段丢失: %v", byTag[chainTagPrefix+"home/0"])
	}
}

func TestBuildChainPlanSkipsMissingHop(t *testing.T) {
	chains := moduleconfig.Chains{Version: 1, MinHops: 2, FallbackChain: "direct"}
	chain := moduleconfig.Chain{
		Name: "office", Enabled: true, Hops: []string{"A", "GONE", "C"}, MinHops: 2,
	}
	selection := ChainSelection{Active: true, Chain: "office", Hops: chain.Hops, Mode: chainModeName("office")}
	nodes := map[string]jsontext.Value{
		"A": mustNode(t, "A", "shadowsocks"),
		"C": mustNode(t, "C", "trojan"),
	}
	plan, err := buildChainPlan(chains, chain, selection, nodes)
	if err != nil {
		t.Fatal(err)
	}
	if !plan.selection.Active {
		t.Fatalf("两跳可用应保持生效: %+v", plan.selection)
	}
	if len(plan.selection.Skipped) != 1 || plan.selection.Skipped[0] != "GONE" {
		t.Fatalf("失效跳未记录: %+v", plan.selection.Skipped)
	}
	if !plan.selection.Degraded {
		t.Fatal("跳过节点后应标记降级")
	}
	// 剩余 A、C 两跳必须被串联为 A -> C。
	outbounds := parseOutbounds(t, plan.outbounds)
	if outbounds[0]["tag"] != chainTagPrefix+"office/0" || outbounds[0]["detour"] != chainTagPrefix+"office/1" {
		t.Fatalf("剩余跳未正确串联: %+v", outbounds[0])
	}
}

func TestBuildChainPlanFallsBackBelowMinHops(t *testing.T) {
	chains := moduleconfig.Chains{Version: 1, MinHops: 2, FallbackChain: "direct"}
	chain := moduleconfig.Chain{
		Name: "edge", Enabled: true, Hops: []string{"A", "GONE1", "GONE2"}, MinHops: 2,
	}
	selection := ChainSelection{Active: true, Chain: "edge", Hops: chain.Hops}
	nodes := map[string]jsontext.Value{"A": mustNode(t, "A", "shadowsocks")}
	plan, err := buildChainPlan(chains, chain, selection, nodes)
	if err != nil {
		t.Fatal(err)
	}
	if plan.selection.Active {
		t.Fatal("可用跳数不足 min_hops 时应回退")
	}
	if plan.selection.Fallback != "direct" {
		t.Fatalf("回退目标错误: %s", plan.selection.Fallback)
	}
	if len(plan.outbounds) != 0 {
		t.Fatal("回退时不应生成链路出站")
	}
}

func TestChainRulesUseClashMode(t *testing.T) {
	rules, err := chainRules("chain_home", "netproxy-chain/home/0")
	if err != nil {
		t.Fatal(err)
	}
	var rule map[string]any
	if err := json.Unmarshal(rules[0], &rule); err != nil {
		t.Fatal(err)
	}
	if rule["clash_mode"] != "chain_home" || rule["outbound"] != "netproxy-chain/home/0" {
		t.Fatalf("规则内容错误: %+v", rule)
	}
}

func TestSelectChainPrefersCarrierMatch(t *testing.T) {
	chains := moduleconfig.Chains{
		Version: 1, MinHops: 1, FallbackChain: "direct",
		Chains: []moduleconfig.Chain{
			{Name: "home", Enabled: true, Priority: 10, Hops: []string{"A"},
				Match: moduleconfig.ChainMatch{SSID: []string{"HomeWiFi"}}},
			{Name: "cmcc", Enabled: true, Priority: 20, Hops: []string{"B"},
				Match: moduleconfig.ChainMatch{MCC: []string{"460"}, MNC: []string{"02"}}},
		},
	}
	// WiFi 生效时不带运营商信息，应命中 SSID 链路。
	if chain, _ := selectChain(chains, NetworkIdentity{NetworkType: "wifi", SSID: "HomeWiFi"}); chain.Name != "home" {
		t.Fatalf("WiFi 匹配失败: %s", chain.Name)
	}
	// 移动网络按 MCC/MNC 命中运营商链路。
	if chain, _ := selectChain(chains, NetworkIdentity{NetworkType: "not_wifi", MCC: "460", MNC: "02"}); chain.Name != "cmcc" {
		t.Fatalf("运营商匹配失败: %s", chain.Name)
	}
	// 未命中任何链路时回退。
	if chain, sel := selectChain(chains, NetworkIdentity{NetworkType: "not_wifi", MCC: "460", MNC: "01"}); chain.Name != "" || sel.Fallback != "direct" {
		t.Fatalf("回退结果错误: %+v", sel)
	}
}

// TestChainOutboundsNativeExitHop 验证出口跳指向 selector 策略组时，上一跳 detour
// 直接引用原始组 tag（而非克隆重命名），使节点面板切换即时生效。
func TestChainOutboundsNativeExitHop(t *testing.T) {
	nodes := map[string]jsontext.Value{
		"A":     mustNode(t, "A", "shadowsocks"),
		"B":     mustNode(t, "B", "trojan"),
		"Proxy": mustNative(t, "Proxy", "selector"),
	}
	// 链路：A -> B -> Proxy（Proxy 为出口跳，指向节点面板选中的策略组）。
	entries, entry, err := chainOutbounds("home", []string{"A", "B", "Proxy"}, nodes)
	if err != nil {
		t.Fatal(err)
	}
	if entry != chainTagPrefix+"home/0" {
		t.Fatalf("入口标签错误: %s", entry)
	}
	outbounds := parseOutbounds(t, entries)
	if len(outbounds) != 2 {
		t.Fatalf("selector 出口跳不应生成独立出站，实际 %d 个", len(outbounds))
	}
	// B（index 1）的 detour 应直接指向原始 "Proxy" 组 tag，而非克隆 tag。
	if got := outbounds[1]["detour"]; got != "Proxy" {
		t.Fatalf("第二跳 detour 应指向原始组 tag Proxy，实际 %v", got)
	}
	// A（index 0）的 detour 指向 B 的克隆 tag。
	if got := outbounds[0]["detour"]; got != chainTagPrefix+"home/1" {
		t.Fatalf("第一跳 detour 错误: %v", got)
	}
}

// TestChainOutboundsOptionalMiddleHop 验证中间跳（第3跳）tag 不存在时被跳过，
// 链路仍能串联剩余跳并生效（“第3跳可选”语义）。
func TestChainOutboundsOptionalMiddleHop(t *testing.T) {
	nodes := map[string]jsontext.Value{
		"A":     mustNode(t, "A", "shadowsocks"),
		"C":     mustNode(t, "C", "vless"),
		"Proxy": mustNative(t, "Proxy", "selector"),
	}
	chains := moduleconfig.Chains{Version: 1, MinHops: 1, FallbackChain: "direct"}
	chain := moduleconfig.Chain{
		Name: "edge", Enabled: true, Hops: []string{"A", "OPTIONAL", "C", "Proxy"}, MinHops: 1,
	}
	selection := ChainSelection{Active: true, Chain: "edge", Hops: chain.Hops, Mode: chainModeName("edge")}
	plan, err := buildChainPlan(chains, chain, selection, nodes)
	if err != nil {
		t.Fatal(err)
	}
	if !plan.selection.Active {
		t.Fatalf("可选跳应被跳过而非整链回退: %+v", plan.selection)
	}
	if len(plan.selection.Skipped) != 1 || plan.selection.Skipped[0] != "OPTIONAL" {
		t.Fatalf("可选跳未正确记录: %+v", plan.selection.Skipped)
	}
	outbounds := parseOutbounds(t, plan.outbounds)
	// A -> C 串联，C 的 detour 指向 Proxy 组。
	if len(outbounds) != 2 {
		t.Fatalf("应只生成 A、C 两个出站，实际 %d", len(outbounds))
	}
	if outbounds[0]["tag"] != chainTagPrefix+"edge/0" || outbounds[0]["detour"] != chainTagPrefix+"edge/1" {
		t.Fatalf("A 跳串联错误: %+v", outbounds[0])
	}
	if outbounds[1]["detour"] != "Proxy" {
		t.Fatalf("C 跳 detour 应指向 Proxy 组: %+v", outbounds[1])
	}
}
