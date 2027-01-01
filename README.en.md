[中文](README.md) | [English](README.en.md)

# CanteenDesk · Employee meal booking

[ZhuaTech](https://www.zhuatech.cn/) · 上海如静知华信息科技有限公司 · v1.0.0

Employees reserve portions for a particular day and meal session. The kitchen prepares confirmed quantities and redeems one pickup code per booking. No table or dine-in checkout is required.

Licensing and customization · [han@zhuatech.cn](mailto:han@zhuatech.cn) · [jack@zhuatech.cn](mailto:jack@zhuatech.cn) · WhatsApp [+86 17521234993](https://wa.me/8617521234993) · WeChat zhuatech / zhuatech2

[Operations in Chinese](docs/operations.md) · [Non-commercial license](LICENSE)

![Bookings](docs/images/orders-1440.png)

## How it works

The employee portal uses calendar days, service windows, dish limits, tier pricing, prepaid balances and timed holds. Kitchen staff can register on behalf of an employee, including parking details. The employee authorizes the debit. Managers set weekday schedules, closures, daily and weekly limits, confirmation and refund policies. Orders, dish totals, activity rankings and transaction history export to XLSX.

One canteen per deployment. The UI is in Chinese. Payments are internal bookkeeping, notifications stay in the app. No external payment, WeChat, SMS, camera or dedicated terminal integration is included. Screenshots use synthetic data from Edge Chromium.

## Employee portal

<img src="docs/images/menu-390.png" width="280" alt="Meal selection"> <img src="docs/images/reserve.png" width="280" alt="Parking request"> <img src="docs/images/pending.png" width="280" alt="Awaiting payment"> <img src="docs/images/payment.png" width="280" alt="Payment"> <img src="docs/images/ticket.png" width="280" alt="Pickup code"> <img src="docs/images/refund.png" width="280" alt="Cancellation"> <img src="docs/images/wallet.png" width="280" alt="Balance history"> <img src="docs/images/messages.png" width="280" alt="Notifications">

## Kitchen and administration

![Kitchen totals](docs/images/prep.png)

![Frequency ranking](docs/images/rank.png)

![Reconciliation](docs/images/ledger.png)

![Meal sessions](docs/images/meals.png)

![Ordering and pickup hours](docs/images/meals-editor.png)

![Date closure](docs/images/pause.png)

![Menu and prices](docs/images/dishes.png)

![Booking rules](docs/images/policy-editor.png)

![Staff booking](docs/images/proxy.png)

![Redemption](docs/images/pickup.png)

![Staff directory](docs/images/accounts.png)

![Audit trail](docs/images/audit.png)

## More screenshots

[Mobile console](docs/images/orders-390.png) · [Order details](docs/images/detail-390.png) · [Edit registration](docs/images/edit-390.png) · [Management login](docs/images/login.png) · [New account](docs/images/new-account.png) · [Search](docs/images/query.png) · [Retry](docs/images/retry.png) · [Conflict handling](docs/images/conflict.png) · [Kitchen inbox](docs/images/notices.png)

## Deployment

Use Node.js 24.19 and Docker Compose v2 with BuildKit. The images build Java 21 / Spring Boot 4.0.7, Vue 3 and Nginx. MySQL 8.4 uses a dedicated volume. Run from the project root.

```sh
node scripts/init-env.js
docker compose -p canteen up -d --build --wait --wait-timeout 240
curl -fsS http://127.0.0.1:4360/api/health
```

Sign in as admin at <http://127.0.0.1:4360/admin.html> using ADMIN_PASSWORD from the private .env file. Change it immediately. Review the sample sessions and dishes, add employees, then register offline deposits. Employees sign in at <http://127.0.0.1:4360/>. Use a same-origin HTTPS reverse proxy and COOKIE_SECURE=true for phones. Times are Asia/Shanghai. Keep the Compose project name stable. Back up with COMPOSE_PROJECT_NAME=canteen node scripts/database.js backup. Restore only into an empty database. Never remove a live volume.

## Tests on a disposable empty database

```sh
npm ci --ignore-scripts
npx playwright install chromium
npm run verify
WEB_PORT=18590 node scripts/init-env.js .env.qa
docker compose -p canteenqa --env-file .env.qa up -d --build --wait --wait-timeout 240
CANTEEN_ENV=.env.qa CHANNEL=chromium npm test
docker compose -p canteenqa --env-file .env.qa stop
```

## Support and terms

Include versions, steps and sanitized screenshots in [issues](https://github.com/zhuatech-han/zhuatech-canteendesk/issues). Include regression tests with contributions. Report security concerns privately to [han@zhuatech.cn](mailto:han@zhuatech.cn).

The source is available for personal study, technical research and non-commercial exchange. Commercial use, enterprise deployment and custom development require prior written authorization. Provided as is without warranty under the [ZhuaTech Non-Commercial Source License](LICENSE). [Third-party terms](vendor/README.md) remain in effect. Design process adapted from [unslop](https://github.com/heydamir/unslop) by Damir Sokolovsky (@heydamir), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).


| WeChat zhuatech | WeChat zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="WeChat zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="WeChat zhuatech2"> |
