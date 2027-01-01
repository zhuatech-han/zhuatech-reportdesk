[中文](README.md) | [English](README.en.md)

# ReportDesk · 知华报告自助查询系统

[知华科技 ZhuaTech](https://www.zhuatech.cn/) · 上海如静知华信息科技有限公司 · v1.0.0 · Spring Boot 4.0.7 / Java 21 · Vue 3 / Wind · MySQL 8.4

检测机构可将多份报告拖入后台，逐份核对手机号后交付。客户也可以先登记样本，由经办人从原单上传结果。客户登录后只能领取本人的文件，机构可以按报告查看领取时间、次数和清理状态。

[部署与操作手册](docs/operations.md) · [非商用许可](LICENSE) · **商业授权或深度定制开发请联系知华科技**

WeChat zhuatech / zhuatech2 · [han@zhuatech.cn](mailto:han@zhuatech.cn) · [jack@zhuatech.cn](mailto:jack@zhuatech.cn) · WhatsApp [+86 17521234993](https://wa.me/8617521234993)

![报告台账](docs/images/reports1440.png)

## 本机启动

安装 Node.js 24.19、Docker Compose v2 和 BuildKit 后，在仓库根目录执行。

```sh
node scripts/init-env.js
docker compose -p reportdesk up -d --build --wait --wait-timeout 240
```

在[后台](http://127.0.0.1:4380/admin.html)使用 admin 和本机私有 .env 中的 ADMIN_PASSWORD 登录并改密。创建客户或上传首份报告，核验本人身份后从账号详情签发一次性登录码，单独交付给客户。客户在[查询入口](http://127.0.0.1:4380/)用手机号和 10 分钟内有效的登录码进入，可自行设置密码。

## 使用边界

单机构、单应用实例。通知仅在站内生成，不提供短信、微信公众号、小程序、支付或硬件连接。截图来自浏览器实测，质检数据为虚构样例，异常页使用模拟响应。

支持 JPG、JPEG、PNG、PDF、Word、Excel 和 PowerPoint。图片和浏览器支持的 PDF 可以预览。每批最多 20 份，每份不超过 8 MiB，合计不超过 24 MiB。**首查清理在服务端取出文件时生效**，网络中断也会消耗领取机会。查看列表和详情不计次。清理后保留业务元数据、审计及独立备份。处理私有资料前请按手册配置访问控制和存储保护。

## 客户查收

<img src="docs/images/customer-login.png" width="260" alt="登录"> <img src="docs/images/inbox.png" width="260" alt="站内通知"> <img src="docs/images/mine390.png" width="260" alt="本人报告"> <img src="docs/images/download.png" width="260" alt="下载记录"> <img src="docs/images/view.png" width="260" alt="扫描件预览"> <img src="docs/images/submit.png" width="260" alt="样本提交"> <img src="docs/images/mobile-samples.png" width="260" alt="送检记录"> <img src="docs/images/sample-detail.png" width="260" alt="样本详情"> <img src="docs/images/menu.png" width="260" alt="移动菜单">

## 批量上传与样本关联


![手机号匹配](docs/images/matched.png)


![按样本交付](docs/images/sample-upload.png)


![样本登记](docs/images/samples.png)


![送检通知](docs/images/admin-notices.png)


![标题修改](docs/images/editor.png)


![查询入口](docs/images/qr.png)



## 用量与权限


![用量统计](docs/images/usage.png)


![访问与操作日志](docs/images/audit.png)


![账号管理](docs/images/accounts.png)


![版本冲突示例](docs/images/conflict.png)


![读取失败示例](docs/images/error.png)



## 桌面与移动布局


![后台列表](docs/images/reports1366.png)


![报告详情](docs/images/reports-detail-1440.png)


![桌面查收](docs/images/mine1440.png)

<img src="docs/images/reports390.png" width="260" alt="手机后台"> <img src="docs/images/reports-detail-390.png" width="260" alt="手机详情"> <img src="docs/images/reports360.png" width="260" alt="窄屏台账"> <img src="docs/images/mine360.png" width="260" alt="手机查收"> <img src="docs/images/mine-detail-390.png" width="260" alt="领取原件"> <img src="docs/images/mine-detail-360.png" width="260" alt="清理规则">

## 回归测试

仅在隔离空库执行。备份与恢复步骤见[操作手册](docs/operations.md)。

```sh
npm ci --ignore-scripts
npx playwright install chromium
npm run verify
WEB_PORT=18702 node scripts/init-env.js .env.qa
docker compose -p reportqa --env-file .env.qa up -d --build --wait --wait-timeout 240
REPORT_ENV=.env.qa CHANNEL=chromium npm test
docker compose -p reportqa --env-file .env.qa stop
```

## 授权与联系

[问题反馈](https://github.com/zhuatech-han/zhuatech-reportdesk/issues)请附版本、复现步骤和脱敏截图。贡献代码请附回归测试。安全问题请私下联系 [han@zhuatech.cn](mailto:han@zhuatech.cn)。

源码公开、非商业使用。软件按现状提供，使用条件及免责声明见 [LICENSE](LICENSE)，第三方版权与许可见 [Wind 资源说明](vendor/README.md)。界面设计流程参考 [unslop](https://github.com/heydamir/unslop)，Damir Sokolovsky（@heydamir），[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)。

本系统由知华科技（上海如静知华信息科技有限公司）提供公开源码学习版本，主要用于个人学习、技术研究与非商业交流。未经书面授权不得商用。企业信息化建设、中小企业数字化转型、中小企业 AI 转型、私有化部署、软件外包、软件项目外包、软件实施、FDE 外包、OPC 技术支持及深度定制开发，请访问知华科技官网 <https://www.zhuatech.cn/>，或添加微信 zhuatech、zhuatech2 咨询。

**商业授权或深度定制开发请联系知华科技**

| 微信 zhuatech | 微信 zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="微信 zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="微信 zhuatech2"> |
