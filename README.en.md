[中文](README.md) | [English](README.en.md)

# ReportDesk · Private report delivery and lookup

[知华科技 ZhuaTech](https://www.zhuatech.cn/) · 上海如静知华信息科技有限公司 · v1.0.0 · Spring Boot 4.0.7 / Java 21 · Vue 3 / Wind · MySQL 8.4

Inspection teams can drop multiple files into a batch, check the phone number assigned to each file and deliver reports to private customer accounts. Customers can also submit samples first. Staff can attach results to the original submission. The portal restricts files to the signed-in recipient, records successful retrievals and clears file contents on first access or expiry.

[Deployment and operations (Chinese)](docs/operations.md) · [Non-commercial license](LICENSE) · **Commercial licensing and customization**

WeChat zhuatech / zhuatech2 · [han@zhuatech.cn](mailto:han@zhuatech.cn) · [jack@zhuatech.cn](mailto:jack@zhuatech.cn) · WhatsApp [+86 17521234993](https://wa.me/8617521234993)

![Report register](docs/images/reports1440.png)

## Run locally

Use Node.js 24.19, Docker Compose v2 and BuildKit. Run from the repository root.

```sh
node scripts/init-env.js
docker compose -p reportdesk up -d --build --wait --wait-timeout 240
```

Open the [console](http://127.0.0.1:4380/admin.html) as admin with the generated ADMIN_PASSWORD in the private .env file. Change it before proceeding. Create a customer or upload a report. Check the recipient's identity offline before issuing a single-use code from account details. Deliver it privately. The [customer portal](http://127.0.0.1:4380/) accepts the phone number and code for ten minutes. Customers can set a password.

## Scope

One organization and one application instance. In-app notifications only. No SMS, WeChat, payments or hardware services are connected. The interface is in Chinese. Screenshots use fictional inspection data. Error screens demonstrate simulated responses.

JPG, JPEG, PNG, PDF, Word, Excel and PowerPoint files are supported. Images and browser-supported PDFs can be previewed. Each batch accepts up to 20 files, 8 MiB each and 24 MiB combined. **First-access deletion takes effect when the server releases the bytes, even if the network fails.** Listing and opening metadata are free of this side effect. Metadata, audit records and separate backups survive file removal. Harden access and storage before handling private information.

## Customer delivery

<img src="docs/images/customer-login.png" width="260" alt="Sign-in"> <img src="docs/images/inbox.png" width="260" alt="Inbox"> <img src="docs/images/mine390.png" width="260" alt="My reports"> <img src="docs/images/download.png" width="260" alt="Download"> <img src="docs/images/view.png" width="260" alt="Image preview"> <img src="docs/images/submit.png" width="260" alt="New sample"> <img src="docs/images/mobile-samples.png" width="260" alt="Samples"> <img src="docs/images/sample-detail.png" width="260" alt="Sample details"> <img src="docs/images/menu.png" width="260" alt="Navigation">

## Batch upload and sample matching


![Recipient matching](docs/images/matched.png)


![Upload from sample](docs/images/sample-upload.png)


![Sample register](docs/images/samples.png)


![New sample notice](docs/images/admin-notices.png)


![Edit title](docs/images/editor.png)


![Private lookup QR](docs/images/qr.png)



## Usage and access


![Usage](docs/images/usage.png)


![Access log](docs/images/audit.png)


![Accounts](docs/images/accounts.png)


![Version conflict test](docs/images/conflict.png)


![Retry test](docs/images/error.png)



## Responsive layouts


![Console](docs/images/reports1366.png)


![Report details](docs/images/reports-detail-1440.png)


![Customer portal](docs/images/mine1440.png)

<img src="docs/images/reports390.png" width="260" alt="Mobile console"> <img src="docs/images/reports-detail-390.png" width="260" alt="Mobile details"> <img src="docs/images/reports360.png" width="260" alt="Narrow console"> <img src="docs/images/mine360.png" width="260" alt="Narrow inbox"> <img src="docs/images/mine-detail-390.png" width="260" alt="Retrieve file"> <img src="docs/images/mine-detail-360.png" width="260" alt="Retention">

## Tests

Use a fresh disposable database. See [operations](docs/operations.md) for backup and restore.

```sh
npm ci --ignore-scripts
npx playwright install chromium
npm run verify
WEB_PORT=18702 node scripts/init-env.js .env.qa
docker compose -p reportqa --env-file .env.qa up -d --build --wait --wait-timeout 240
REPORT_ENV=.env.qa CHANNEL=chromium npm test
docker compose -p reportqa --env-file .env.qa stop
```

## Support and terms

Include versions, steps and sanitized screenshots in [issues](https://github.com/zhuatech-han/zhuatech-reportdesk/issues). Include regression tests with contributions. Report security concerns privately to [han@zhuatech.cn](mailto:han@zhuatech.cn).

The source is available for personal study, technical research and non-commercial exchange. Commercial use, enterprise deployment and custom development require prior written authorization. Provided as is without warranty under the [ZhuaTech Non-Commercial Source License](LICENSE). [Third-party terms](vendor/README.md) remain in effect. Design process adapted from [unslop](https://github.com/heydamir/unslop) by Damir Sokolovsky (@heydamir), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).


| WeChat zhuatech | WeChat zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="WeChat zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="WeChat zhuatech2"> |
