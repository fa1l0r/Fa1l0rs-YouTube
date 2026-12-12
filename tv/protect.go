package libv2ray
import (
 "syscall"
 "errors"
 "github.com/xtls/xray-core/transport/internet"
)

// Protect only Xray sockets. Excluding the app UID would bypass YouTube too.
type TvProtector interface { Bypass(fd int32) bool }

func InstallTvProtector(p TvProtector) error {
 apply := func(_, _ string, c syscall.RawConn) error {
  ok := false
  if err := c.Control(func(fd uintptr){ok=p.Bypass(int32(fd))}); err!=nil{return err}
  if !ok{return errors.New("VPN socket protection failed")}
  return nil
 }
 if err:=internet.RegisterDialerController(apply); err!=nil{return err}
 return internet.RegisterListenerController(apply)
}
