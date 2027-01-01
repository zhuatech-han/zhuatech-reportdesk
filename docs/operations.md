# ReportDesk 1.0 部署与操作

单机构、单后端实例，管理界面与查询页均为中文。请先查看[非商用许可](../LICENSE)。示例命令用于 macOS 或 Linux 的 POSIX shell。

## 初次部署

准备 Node.js 24.19、Docker Compose v2 和 BuildKit。首次构建需要能访问 Maven Central、npm 和 Docker 镜像仓库。无需在宿主机安装 Java 或数据库。

```sh
node scripts/init-env.js
docker compose -p reportdesk up -d --build --wait --wait-timeout 240
docker compose -p reportdesk ps
```

默认仅监听 127.0.0.1:4380。先用本机编辑器查看私有 .env，访问 [管理入口](http://127.0.0.1:4380/admin.html)，用 admin 与 ADMIN_PASSWORD 登录，点击右上角改密。初始化程序不会覆盖已有配置，启动只在空库创建主管，之后修改环境变量无法重置账号。保管好数据库凭据与管理员密码。停机使用 docker compose -p reportdesk stop，恢复使用同项目名 up -d --wait。禁止对业务卷执行 down -v。

对外使用前，按许可获得授权。将受信任的 HTTPS 反向代理指向回环地址，保留站点根路径，设置 COOKIE_SECURE=true 并重建服务。不要暴露 MySQL 和后端端口。代理须限制登录和上传频率，避免记录手机号查询字符串、正文、Cookie 或验证码，设置适当的上传大小和超时。内置限流按直连来源计算，在反代后可能共享额度。二维码使用当前站点域名，本机回环码不能供外部手机访问。

## 从送检到领取

1. **分配账号。** 主管在账号管理中新建经办人并单独交付初始密码。经办人可管理同一机构的报告台账、样本和用量，无权签发登录码、撤回或调阅客户文件。主管可查日志、停启账号和撤回，文件接口也仅允许收件客户调用。停用立即使旧会话失效。主管同时拥有签发登录码能力，须按高权限人员管理。
2. **客户先提交。** 主管可提前创建客户，在核实本人和手机号后点击账号详情的签发登录码，通过已验证的独立渠道交付。8 位码仅显示一次，10 分钟有效，5 次错误后失效，再签发使旧码失效。客户用手机号和该码登录[客户入口](http://127.0.0.1:4380/)，可在改密中留空原密码首次设密，以后需原密码。未接短信、公众号、小程序或第三方登录，系统不自行向手机发码。需再次核验时可重新签发。不要把登录码放在群聊或工单。
3. **登记样本。** 客户填写唯一编码、检测项目、取样时间、委托人，可选年龄和证件号。手机号由登录身份确定。界面展示北京时间。经办人员收到站内通知，在样本详情上传，系统锁定收件人。首次关联报告后显示已出报告，全部撤回后恢复待上传。清理文件仍保留出具记录。
4. **直接交付。** 在报告台账点上传报告，拖入或选择多份文件。文件名如“轴承复检_19900000032.pdf”（虚构示例）会填入手机号，没有号码时逐行填写。不同号码冲突应移除文件、核对后改名再传。确认时为新手机号建立客户档案，随后按第 2 步核实身份。一个文件对应一份报告。同一客户仍在库的相同内容不能重复提交。一次提交失败整批回滚，超时先查台账。上传后只能改标题，错投请立即由主管撤回，再核实重发。
5. **客户领取。** 客户在站内通知点前往报告，或在我的报告按名称、样本编码或报告编号筛选。查询二维码只含定位信息，仍需登录且只能查本人。图片可预览，PDF 预览依赖浏览器能力，Office 文件请下载后使用受信任工具打开。站内通知的已读与报告查看分开记录。已撤回或清理的历史通知以报告详情状态为准。

## 文件、统计和清理

支持 JPG、JPEG、PNG、PDF、DOC、DOCX、XLS、XLSX、PPT、PPTX。单文件最大 8 MiB，单批最多 20 份且总量不超过 24 MiB。服务端检查文件名、扩展名和文件头，现代 Office 格式检查压缩包中的对应主文件并限制展开量。旧 Office 仅识别通用 OLE 头。格式检查不能保证文件安全，实际使用须限制上传者、检查内容及恶意文件。

每批设置保留 1 至 3650 天，默认 30 天，按上传时间加天数计算。到期即拒绝文件请求。定时任务每轮结束 15 秒后再执行，单轮最多 200 份。可选首查清理，此时首次成功取出或到期任一条件先满足便清除。**首查清理只保证服务器交付一次**，连接中断也不能重试。需留存时优先下载。预览后可在本次页面保存，关闭后无法找回。

列表、筛选、详情和二维码不计次。一次成功取出原件记一次查询，下载为其中的子集，保存当前预览不重复请求。用量统计按北京时间和操作流水汇总，查询流量为服务端交付的文件字节，不计 HTTP 开销，也不代表终端已保存。撤回、首查和到期清理将活动表中的文件内容置空，保留标题、原文件名、关联、摘要、统计和审计。主管可按对象 ID 查询文件访问记录，非文件操作的 ID 指相应账号、样本或通知。报告 ID 为 R 后数字去掉前导零。

数据库含明文业务字段、文件和证件号，证件号仅在返回列表时脱敏。默认采用 MySQL 卷，不提供应用层静态加密。仅收集必要信息，保护宿主机、卷、日志、二进制日志与备份，另行配置加密、访问控制和到期销毁。清理当前文件不会追溯删除备份或接收方副本。投产前评审数据留存和合规要求。

## 备份与恢复演练

在维护窗口停写，保留数据库运行。备份含私有文件和账户哈希，需要足够空间与内存，脚本适合小型库。使用可信来源单独保管 .sql 和 .sha256。

```sh
docker compose -p reportdesk stop web backend
COMPOSE_PROJECT_NAME=reportdesk node scripts/database.js backup
docker compose -p reportdesk up -d --wait
```

仅恢复到全新的空库。将 FILE 替换为上一步实际输出，保留同名校验文件。恢复脚本校验内容与目标空库，拒绝覆盖。恢复后沿用原业务密码，新环境文件的数据库口令由新库使用。

```sh
FILE=backups/reportdesk-实际时间戳.sql
WEB_PORT=4381 node scripts/init-env.js .env.restore
docker compose -p reportrestore --env-file .env.restore up -d --wait mysql
COMPOSE_PROJECT_NAME=reportrestore REPORT_ENV=.env.restore node scripts/database.js restore-new "$FILE"
docker compose -p reportrestore --env-file .env.restore up -d --build --wait --wait-timeout 240
```

核对各表行数及文件校验，隔离验证主管登录、客户归属、未到期报告下载和到期拒绝。恢复旧快照可能恢复此前已撤回或首查清理的内容，重新开放前须对照后续操作日志处理，停止旧实例再切换流量。

## 验证和排障

```sh
npm ci --ignore-scripts
npx playwright install chromium
npm run verify
WEB_PORT=18702 node scripts/init-env.js .env.qa
docker compose -p reportqa --env-file .env.qa up -d --build --wait --wait-timeout 240
REPORT_ENV=.env.qa CHANNEL=chromium npm test
docker compose -p reportqa --env-file .env.qa stop
```

测试会写入虚构数据，只在全新隔离库运行。浏览器截图位于 review/screens。默认浏览器通道为 msedge。CI 在 Ubuntu 上使用 Chromium。Wind 样式由 Nginx 同源提供，Vite 会提示构建时未解析 /wind.css。

服务异常先执行 docker compose -p reportdesk ps 和 docker compose -p reportdesk logs --tail 80 backend。401 重新登录，403 核对入口、账号和权限，404 核对归属，409 刷新检查重复与版本，410 文件已清理或过期，413 缩小批次，429 等待限流恢复，503 检查数据库和迁移。提交问题请附版本与脱敏步骤，不提交私有配置、原始报告或数据库。
