# 门店智能补货助手

面向单店单仓的补货服务。根据近期销量、可售库存和在途货计算补货建议，支持查询缺货风险、生成草稿、调整数量和确认要货。店长也可以通过 Agent 查询依据和原因。

Java 21 · Spring Boot 3.5 · Spring MVC · MyBatis · MySQL 8 · Flyway · Spring AI 1.1

[项目计划书](docs/项目计划书.md)

## 本地启动

需要 JDK 21、Maven 和 MySQL 8.4。使用 Docker 启动项目的独立数据库，然后启动后端。以下命令使用 PowerShell 7。

```powershell
$env:MYSQL_PASSWORD = Read-Host -MaskInput '本地数据库密码'
docker compose up -d --wait mysql
$env:SPRING_PROFILES_ACTIVE = 'demo'
mvn spring-boot:run
```

已经有 MySQL 时，可以创建空白数据库并设置 `MYSQL_URL`、`MYSQL_USER`、`MYSQL_PASSWORD`，直接启动应用。默认连接 `127.0.0.1:3307/replenishment`，账号为 `replenishment`。Flyway 在启动时建表，`demo` 配置在首次运行时写入草莓、销量和到货样例。复现草莓案例请使用新建的演示库，样例日期按首次启动日生成。

服务默认监听 `127.0.0.1:8086`。本地演示使用请求里的 `confirmedBy` 标记操作人。

## 打开补货工作台

后端启动后，另开一个终端进入 `frontend`。前端使用 Vue 3 和 TypeScript，需要 Node.js 20.19+（20 系列）或 22.12+。

```powershell
cd frontend
npm ci
npm run dev
```

打开 http://127.0.0.1:5173/，从「库存总览」选择商品、查看建议并创建草稿。「补货单」会显示最近的草稿和已确认记录。「补货助手」遵循后端的 Agent 配置。开发代理默认转发到 `127.0.0.1:8086`，可用 `STORE_API_TARGET` 修改。

运行 `npm run build` 生成 `frontend/dist`，使用 `npm run preview` 在 http://127.0.0.1:4173/ 预览构建。

## 演示补货

```powershell
$api = 'http://127.0.0.1:8086/api'
$skuId = (Invoke-RestMethod "$api/skus")[0].id
$suggestion = Invoke-RestMethod "$api/skus/$skuId/replenishment-suggestion?days=2"
$suggestion | Select-Object suggestedQuantity, firstStockoutDate, inboundWithinHorizon

$draft = Invoke-RestMethod "$api/replenishments/drafts" -Method Post -ContentType 'application/json' `
    -Body (@{skuId=$skuId; days=2} | ConvertTo-Json -Compress)
$order = Invoke-RestMethod "$api/replenishments/$($draft.id)/confirm" -Method Post -ContentType 'application/json' `
    -Body (@{quantity=12; confirmedBy='Demo Manager'} | ConvertTo-Json -Compress)
Invoke-RestMethod "$api/replenishments/$($order.id)"
```

当天预计先缺货，次日的 10 盒计入两天周期，下周的 20 盒留作参考。计算为 `24 + 6 - 9 - 10 = 11` 盒，确认后的单据数量为 12 盒。重复确认同一草稿会返回原确认结果。补货依据变动时，接口返回 `409` 和 `currentSuggestion`。

日均需求使用最近 14 天内未缺货的营业日。有效天数少于 3 时返回 `INSUFFICIENT_SALES`。预测按门店时区从当天开始，约定当天在途货先入库再扣减当日需求。逾期或规划期外的在途件保留在证据列表里，由店长复核。

## 启用 Agent

在启动后端的终端中设置环境变量，再启动服务。用百炼工作空间的 OpenAI 兼容地址填 `AGENT_BASE_URL`，保留末尾的 `/v1`。模型默认 `qwen-plus`，可以用 `AGENT_MODEL` 选择账户下支持工具调用的模型。

```powershell
$env:DASHSCOPE_API_KEY = Read-Host -MaskInput '百炼 API Key'
$env:AGENT_BASE_URL = Read-Host '工作空间的 OpenAI 兼容地址'
$env:SPRING_PROFILES_ACTIVE = 'demo,agent'
mvn spring-boot:run
```

服务启动后请求 Agent。

```powershell
$api = 'http://127.0.0.1:8086/api'
$skuId = (Invoke-RestMethod "$api/skus")[0].id
Invoke-RestMethod "$api/assistant/chat" -Method Post -ContentType 'application/json; charset=utf-8' `
    -Body (@{skuId=$skuId; days=2; question='昨天销量低，为什么还要补货？'} | ConvertTo-Json -Compress)
```

`calledTools` 记录本次执行过的 Java 工具。执行补货计算工具后，响应中的 `suggestion` 会带出计算值与依据。Agent 读取请求选定的 SKU，工具执行最多四轮。生成和确认补货单由独立的 HTTP 接口处理。

## 测试

`mvn test` 执行计算规则测试。使用独立的空白 MySQL 测试库执行完整联调，测试会创建演示记录和补货单。

```powershell
$env:MYSQL_URL = 'jdbc:mysql://127.0.0.1:3307/replenishment_it?connectionTimeZone=Asia/Shanghai'
$env:MYSQL_USER = 'replenishment_test'
$env:MYSQL_PASSWORD = Read-Host -MaskInput '测试数据库密码'
$env:RUN_MYSQL_TESTS = 'true'
mvn clean verify
```

联调覆盖真实 MySQL 迁移、库存变动冲突、并发确认，以及本地 OpenAI 兼容测试服务发起工具调用的完整往返。百炼云端联调使用自己的工作空间配置。

参考 [有赞门店要货手册](https://www.youzan.com/doc/chain/store-replenishment)、[Spring AI 工具调用](https://docs.spring.io/spring-ai/reference/1.1/api/tools.html)和[百炼工具调用](https://help.aliyun.com/zh/model-studio/qwen-function-calling)。
