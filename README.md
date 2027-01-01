[中文](README.md) | [English](README.en.md)

# CanteenDesk · 知华食堂订餐与报餐系统

[知华科技（上海如静知华信息科技有限公司）](https://www.zhuatech.cn/) · v1.0.0 · Spring Boot、Vue 3、MySQL 8.4

员工选用餐日期和餐次，按份报餐。食堂按已确认的菜品份数备餐，到窗口凭一次性取餐码核销。适用于单位内部预订，无需选择桌台或扫桌码。

**商业授权或深度定制开发请联系知华科技**　微信 zhuatech、zhuatech2 · [微信二维码](#授权与联系) · [han@zhuatech.cn](mailto:han@zhuatech.cn)

[部署与操作手册](docs/operations.md) · [非商用许可](LICENSE)

![报餐记录](docs/images/orders-1440.png)

## 使用范围

单食堂独立部署。按星期排餐，支持指定日停订、平日与周末定价、等级折扣、日周次数上限、菜品限量和待支付超时释放。食堂人员代订可登记车位，由员工本人确认储值扣款。支持人工确认、按比例退回、前一日提醒和满场空位订阅。报餐、备餐、员工年季月排名和储值流水可导出 XLSX。

储值为内部账本，线下收款。提醒仅在站内显示。未接微信支付、公众号、小程序、短信、摄像头或硬件终端。图片来自 Edge Chromium 多宽度测试，全部为虚构业务数据。

## 员工报餐

<img src="docs/images/menu-390.png" width="280" alt="手机选餐"> <img src="docs/images/reserve.png" width="280" alt="车位登记"> <img src="docs/images/pending.png" width="280" alt="待支付"> <img src="docs/images/payment.png" width="280" alt="储值结算"> <img src="docs/images/ticket.png" width="280" alt="取餐码"> <img src="docs/images/refund.png" width="280" alt="退回确认"> <img src="docs/images/wallet.png" width="280" alt="个人流水"> <img src="docs/images/messages.png" width="280" alt="站内提醒">

## 食堂管理与报表

![备餐汇总](docs/images/prep.png)

![员工频次](docs/images/rank.png)

![储值对账](docs/images/ledger.png)

![用餐场次](docs/images/meals.png)

![截单与取餐时间](docs/images/meals-editor.png)

![指定日停订](docs/images/pause.png)

![菜品与价格](docs/images/dishes.png)

![报餐规则](docs/images/policy-editor.png)

![代订登记](docs/images/proxy.png)

![取餐核销](docs/images/pickup.png)

![人员档案](docs/images/accounts.png)

![操作日志](docs/images/audit.png)

## 更多实测页面

[手机管理](docs/images/orders-390.png) · [订单详情](docs/images/detail-390.png) · [修改登记](docs/images/edit-390.png) · [管理登录](docs/images/login.png) · [新增账号](docs/images/new-account.png) · [报餐查询](docs/images/query.png) · [失败重试](docs/images/retry.png) · [冲突处理](docs/images/conflict.png) · [食堂提醒](docs/images/notices.png)

## 安装启动

准备 Node.js 24.19 和支持 BuildKit 的 Docker Compose v2。镜像编译 Java 21 / Spring Boot 4.0.7 后端和 Vue 3 前端，使用 Nginx 与独立 MySQL 8.4 卷。在项目根目录执行。

```sh
node scripts/init-env.js
docker compose -p canteen up -d --build --wait --wait-timeout 240
curl -fsS http://127.0.0.1:4360/api/health
```

[管理端](http://127.0.0.1:4360/admin.html)账号为 admin，初始密码见本机 .env 中的 ADMIN_PASSWORD，首次进入立即改密。核对场次和菜品，新增员工并登记线下充值。[员工端](http://127.0.0.1:4360/)按员工账号登录。对外访问需同源 HTTPS 和安全 Cookie。时间按北京时间。备份、恢复和权限见手册。

## 隔离测试

仅在一次性空库运行。测试会写入样例数据并等待真实超时。

```sh
npm ci --ignore-scripts
npx playwright install chromium
npm run verify
WEB_PORT=18590 node scripts/init-env.js .env.qa
docker compose -p canteenqa --env-file .env.qa up -d --build --wait --wait-timeout 240
CANTEEN_ENV=.env.qa CHANNEL=chromium npm test
docker compose -p canteenqa --env-file .env.qa stop
```

## 授权与联系

[问题反馈](https://github.com/zhuatech-han/zhuatech-canteendesk/issues)请附版本、复现步骤和脱敏截图。贡献代码请附回归测试。安全问题请私下联系 [han@zhuatech.cn](mailto:han@zhuatech.cn)。

源码公开、非商业使用。软件按现状提供，使用条件及免责声明见 [LICENSE](LICENSE)，第三方版权与许可见 [Wind 资源说明](vendor/README.md)。界面设计流程参考 [unslop](https://github.com/heydamir/unslop)，Damir Sokolovsky（@heydamir），[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)。

本系统由知华科技（上海如静知华信息科技有限公司）提供公开源码学习版本，主要用于个人学习、技术研究与非商业交流。未经书面授权不得商用。企业信息化建设、中小企业数字化转型、中小企业 AI 转型、私有化部署、软件外包、软件项目外包、软件实施、FDE 外包、OPC 技术支持及深度定制开发，请访问知华科技官网 <https://www.zhuatech.cn/>，或添加微信 zhuatech、zhuatech2 咨询。

**商业授权或深度定制开发请联系知华科技**

| 微信 zhuatech | 微信 zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="微信 zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="微信 zhuatech2"> |
