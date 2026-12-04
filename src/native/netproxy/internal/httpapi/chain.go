package httpapi

import (
	"context"
	"net/http"
	"strings"

	moduleconfig "github.com/Fanju6/NetProxy-Magisk/src/native/netproxy/internal/config"
	"github.com/Fanju6/NetProxy-Magisk/src/native/netproxy/internal/contract"
	"github.com/Fanju6/NetProxy-Magisk/src/native/netproxy/internal/module"
)

// registerChain 注册链路管理端点，供管理器图形化编辑链路配置。
func (s *Server) registerChain() {
	s.route("GET /api/v1/chain", resourceReadTimeout, false, s.readChain)
	s.route("PUT /api/v1/chain", resourceWriteTimeout, true, s.saveChain)
	s.route("POST /api/v1/chain/select", resourceWriteTimeout, false, s.selectChain)
	s.route("POST /api/v1/chain/toggle", resourceWriteTimeout, false, s.toggleChain)
}

// readChain 返回链路管理总开关、链路列表与最近一次解析结果。
func (s *Server) readChain(ctx context.Context, r *http.Request) (contract.Result, error) {
	if _, err := resourceQuery(r); err != nil {
		return contract.Result{}, err
	}
	data, err := module.ReadChainStatus(ctx, s.options)
	return contract.Success("chain.status", "链路状态", data), err
}

// saveChain 整份替换链路配置；校验失败不落盘，代理运行时立即重载。
func (s *Server) saveChain(ctx context.Context, r *http.Request) (contract.Result, error) {
	var input moduleconfig.Chains
	if err := resourceDecode(r, &input); err != nil {
		return contract.Result{}, err
	}
	data, err := module.ApplyChains(ctx, s.options, input)
	return contract.Success("chain.saved", "链路配置已保存", data), err
}

// selectChain 手动锁定一条链路；name 为 auto 恢复自动选择。
func (s *Server) selectChain(ctx context.Context, r *http.Request) (contract.Result, error) {
	var input struct {
		Name string `json:"name"`
	}
	if err := resourceDecode(r, &input); err != nil {
		return contract.Result{}, err
	}
	if strings.TrimSpace(input.Name) == "" {
		return contract.Result{}, invalid("链路名称不能为空，自动选择请使用 auto")
	}
	data, err := module.SelectChain(ctx, s.options, input.Name)
	return contract.Success("chain.selected", "链路已切换", data), err
}

// toggleChain 切换链路管理总开关。
func (s *Server) toggleChain(ctx context.Context, r *http.Request) (contract.Result, error) {
	var input struct {
		Enabled bool `json:"enabled"`
	}
	if err := resourceDecode(r, &input); err != nil {
		return contract.Result{}, err
	}
	data, err := module.SetChainsEnabled(ctx, s.options, input.Enabled)
	return contract.Success("chain.toggled", "链路管理开关已更新", data), err
}
