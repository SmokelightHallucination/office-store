# Магазин оргтехники — REST API

Java 21, Spring Boot, Spring JDBC и PostgreSQL. Для запуска нужны JDK 21, Maven и пустая база PostgreSQL office_store в UTF-8. Учётной записи БД нужны права на создание таблиц в этой базе.

В PowerShell из каталога проекта выполните команды, указав свои реквизиты подключения.

```powershell
$env:DB_URL = 'jdbc:postgresql://localhost:5432/office_store'
$env:DB_USER = 'postgres'
$env:DB_PASSWORD = '<пароль локальной базы>'
mvn spring-boot:run
```

Сервер слушает порт 8080. При запуске создаются таблицы и четыре демонстрационных товара. Повторный запуск сохраняет остатки.

| Метод | Путь | Результат |
|---|---|---|
| GET | /api/products?category=MFP&inStock=true | Каталог. Доступен также поиск по части названия через search |
| GET | /api/products/1 | Карточка МФУ |
| GET | /api/products/1/cartridges | Совместимые картриджи |
| POST | /api/orders | Создание заказа, код 201 и ссылка на квитанцию в Location |
| GET | /api/orders/{uuid} | Номер, статус и сумма заказа |

Пример оформления заказа из PowerShell на свежей базе:

```powershell
$json = '{"customerName":"Ivan","phone":"+79000000000","items":[{"productId":1,"quantity":1},{"productId":2,"quantity":2}]}'
Invoke-RestMethod http://localhost:8080/api/orders -Method Post -ContentType application/json -Body $json
```

Ожидаемая сумма 29000 рублей. Остатки товаров 1 и 2 после покупки равны единице. Повтор запроса на этих остатках возвращает 409 и откатывает всю операцию. Каждая успешная отправка создаёт отдельный заказ. Неверные поля дают 400, неизвестная квитанция — 404. Публичная квитанция по UUID не содержит имени и телефона покупателя.

## API менеджера

Перед запуском приложения задайте секрет для локальной демонстрации в том же окне PowerShell.

```powershell
$env:MANAGER_TOKEN = [guid]::NewGuid().ToString('N')
$headers = @{ Authorization = "Bearer $env:MANAGER_TOKEN" }
```

Все маршруты ниже требуют этот заголовок. Если переменная сервера пуста, доступ закрыт. В клиентский JavaScript общий секрет помещать нельзя. Для будущего браузерного кабинета предусмотрите вход через серверную сессию.

| Метод | Путь | Параметры или тело JSON |
|---|---|---|
| GET | /api/manager/orders | Необязательные status, limit (1–100), offset |
| GET | /api/manager/orders/{id} | Данные покупателя, позиции, количество и цены на момент продажи |
| PUT | /api/manager/orders/{id}/status | {"status":"READY"} или {"status":"ISSUED"} |
| PUT | /api/manager/products/{id}/price | {"price":24999.90} |
| PUT | /api/manager/products/{id}/stock | {"expectedStock":3,"stock":8} |

Очередь отсортирована от новых заказов к старым. Допустимая последовательность статусов — NEW → READY → ISSUED. Повтор текущего статуса успешен. Пропуск этапа или возврат даёт 409. Изменение цены действует для будущих заказов.

Для пополнения передайте остаток, показанный при открытии карточки, в expectedStock и новый итог в stock. Если за это время товар купили, сервер вернёт 409. Перечитайте карточку и пересчитайте итог по свежим данным.
