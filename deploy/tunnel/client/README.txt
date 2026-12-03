保税维修平台 · 数据库通道安装说明
================================

这一步只需要做一次，装完之后开机自动连接，以后不用再管。

【准备】
1. 把这个文件夹整个复制到本机，例如放在 D:\bonded-tunnel\
   （不要放在桌面以外的移动硬盘或网盘同步目录里）
2. 确认电脑能上网，能访问公司给的服务器地址。

【安装】
在文件夹空白处按住 Shift 点右键 →"在此处打开 PowerShell 窗口"，粘贴执行：

    powershell -ExecutionPolicy Bypass -File install.ps1

看到"[OK] 隧道已建立"即成功。

【提示"执行策略"或"禁止运行脚本"】
按上面带 -ExecutionPolicy Bypass 的写法执行即可绕过，不影响系统设置。

【出错怎么办】
先跑自检，它会指出原因：

    powershell -ExecutionPolicy Bypass -File install.ps1 -Check

- 提示"本机 127.0.0.1:3307 未监听"：多半是当前网络屏蔽了 22 端口（访客网络、
  部分单位内网会屏蔽）。换个网络（如手机热点）再试，或联系运维。
- 提示"未找到 ssh"：设置 → 应用 → 可选功能 → 添加功能 → 装 OpenSSH 客户端。
- 重装系统或换电脑：把私钥连同这个文件夹一起带过去，重跑 install.ps1；
  也可以让运维重新发一个安装包（旧包会在服务端作废）。

【卸载】
    powershell -ExecutionPolicy Bypass -File install.ps1 -Uninstall

【安全说明】
本文件夹里的 id_br_tunnel 就是这台电脑的通道钥匙：谁拿到它，谁就能连上申报
数据库，等同拿到你们的申报通道。所以请只放在本机，不要发给别人、不要上传到
网盘或聊天工具。钥匙丢了请联系运维作废重发。

通道装好后，请在"海关申报客户端"的数据库配置里填：
    jdbc:mysql://localhost:3307/bonded_repair
用户名和密码由运维单独提供，不要用在别处。
