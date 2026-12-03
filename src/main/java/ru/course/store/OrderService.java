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
        db.sql("insert into sale(id, customer_name, phone) values (?, ?, ?)")
                .params(id, request.customerName().strip(), request.phone()).update();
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
