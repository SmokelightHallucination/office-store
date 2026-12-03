package ru.course.store;

import java.math.BigDecimal;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class OrderService {
    private final JdbcClient db;

    OrderService(JdbcClient db) {
        this.db = db;
    }

    @Transactional
    public OrderController.Receipt checkout(OrderController.Request request) {
        if (request.customerName() == null || request.customerName().isBlank()
                || request.customerName().length() > 100 || request.phone() == null
                || !request.phone().matches("[+]?[0-9]{10,15}")) {
            throw invalid("Укажите имя и телефон из 10–15 цифр");
        }
        if (request.items() == null || request.items().isEmpty() || request.items().size() > 100) {
            throw invalid("Заказ должен содержать от 1 до 100 позиций");
        }
        // Все транзакции обновляют товары в одном порядке, чтобы избежать взаимных блокировок.
        var quantities = new TreeMap<Long, Integer>();
        for (var item : request.items()) {
            if (item == null || item.productId() < 1 || item.quantity() < 1
                    || quantities.putIfAbsent(item.productId(), item.quantity()) != null) {
                throw invalid("Проверьте количество и удалите повторяющиеся позиции");
            }
        }
        UUID id = UUID.randomUUID();
        int created = db.sql("""
                insert into sale(id, customer_name, phone, checkout_key) values (:id, :name, :phone, :key)
                on conflict (checkout_key) do nothing
                """).param("id", id).param("name", request.customerName().strip())
                .param("phone", request.phone()).param("key", request.checkoutKey()).update();
        if (created == 0) {
            return existingCheckout(request, quantities);
        }
        for (var entry : quantities.entrySet()) {
            var price = db.sql("""
                    update product set stock = stock - :qty
                    where id = :id and stock >= :qty returning price
                    """).param("qty", entry.getValue()).param("id", entry.getKey())
                    .query(BigDecimal.class).optional()
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                            "Товар недоступен в нужном количестве, код " + entry.getKey()));
            db.sql("insert into sale_item(sale_id, product_id, quantity, unit_price) values (?, ?, ?, ?)")
                    .params(id, entry.getKey(), entry.getValue(), price).update();
        }
        return receipt(id);
    }

    private OrderController.Receipt existingCheckout(OrderController.Request request, TreeMap<Long, Integer> quantities) {
        var existingId = db.sql("""
                select id from sale where checkout_key = ? and customer_name = ? and phone = ?
                """).params(request.checkoutKey(), request.customerName().strip(), request.phone()).query(UUID.class).optional();
        if (existingId.isPresent()) {
            var items = db.sql("select product_id, quantity from sale_item where sale_id = ?")
                    .param(existingId.get()).query(OrderController.Item.class).list();
            if (items.size() == quantities.size() && items.stream()
                    .allMatch(item -> Integer.valueOf(item.quantity()).equals(quantities.get(item.productId())))) {
                return receipt(existingId.get());
            }
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, "С этим ключом уже оформлен другой заказ");
    }

    OrderController.Receipt receipt(UUID id) {
        return db.sql("""
                select s.id, s.status, sum(i.quantity * i.unit_price) as total
                from sale s join sale_item i on i.sale_id = s.id where s.id = ? group by s.id
                """).param(id).query(OrderController.Receipt.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Заказ не найден"));
    }

    private static ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
