package ru.course.store;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/manager")
class ManagerController {
    enum Status { NEW, READY, ISSUED }
    record Summary(UUID id, String customerName, String phone, OffsetDateTime createdAt,
                   String status, BigDecimal total) {}
    record Line(long productId, String name, int quantity, BigDecimal unitPrice) {}
    record Detail(Summary order, List<Line> items) {}
    record StatusChange(Status status) {}
    record PriceChange(BigDecimal price) {}
    record StockChange(Integer expectedStock, Integer stock) {}

    private static final String SUMMARY = """
            select s.id, s.customer_name, s.phone, s.created_at, s.status,
                   (select sum(quantity * unit_price) from sale_item where sale_id = s.id) as total
            from sale s
            """;

    private final JdbcClient db;

    ManagerController(JdbcClient db) {
        this.db = db;
    }

    @GetMapping("/orders")
    List<Summary> orders(@RequestParam(required = false) Status status,
                         @RequestParam(defaultValue = "50") int limit,
                         @RequestParam(defaultValue = "0") int offset) {
        if (limit < 1 || limit > 100 || offset < 0) throw invalid("Проверьте параметры страницы");
        return db.sql(SUMMARY + """
                where (cast(:status as text) is null or s.status = :status)
                order by s.created_at desc, s.id limit :limit offset :offset
                """).param("status", status == null ? null : status.name())
                .param("limit", limit).param("offset", offset).query(Summary.class).list();
    }

    @GetMapping("/orders/{id}")
    Detail detail(@PathVariable UUID id) {
        Summary summary = summary(id);
        var items = db.sql("""
                select i.product_id, p.name, i.quantity, i.unit_price
                from sale_item i join product p on p.id = i.product_id
                where i.sale_id = ? order by i.product_id
                """).param(id).query(Line.class).list();
        return new Detail(summary, items);
    }

    @PutMapping("/orders/{id}/status")
    @Transactional
    public Summary status(@PathVariable UUID id, @RequestBody StatusChange change) {
        if (change.status() == null) throw invalid("Укажите статус");
        Summary current = db.sql(SUMMARY + " where s.id = ? for update of s")
                .param(id).query(Summary.class).optional().orElseThrow(ManagerController::missing);
        Status target = change.status();
        Status previous = Status.valueOf(current.status());
        if (target == previous) return current;
        if (!(previous == Status.NEW && target == Status.READY
                || previous == Status.READY && target == Status.ISSUED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Недопустимый переход статуса");
        }
        db.sql("update sale set status = ? where id = ?").params(target.name(), id).update();
        return summary(id);
    }

    @PutMapping("/products/{id}/price")
    CatalogController.Product price(@PathVariable long id, @RequestBody PriceChange change) {
        BigDecimal value = change.price();
        if (value == null || value.signum() < 0 || value.stripTrailingZeros().scale() > 2
                || value.compareTo(new BigDecimal("9999999999.99")) > 0) throw invalid("Проверьте цену");
        return db.sql("update product set price = ? where id = ? returning *")
                .params(value, id).query(CatalogController.Product.class).optional()
                .orElseThrow(ManagerController::missing);
    }

    @PutMapping("/products/{id}/stock")
    CatalogController.Product stock(@PathVariable long id, @RequestBody StockChange change) {
        if (change.stock() == null || change.expectedStock() == null
                || change.stock() < 0 || change.expectedStock() < 0) throw invalid("Проверьте остатки");
        var result = db.sql("update product set stock = ? where id = ? and stock = ? returning *")
                .params(change.stock(), id, change.expectedStock()).query(CatalogController.Product.class).optional();
        if (result.isPresent()) return result.get();
        if (!db.sql("select exists(select 1 from product where id = ?)").param(id)
                .query(Boolean.class).single()) throw missing();
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Остаток изменился. Обновите карточку товара");
    }

    private Summary summary(UUID id) {
        return db.sql(SUMMARY + " where s.id = ?").param(id).query(Summary.class)
                .optional().orElseThrow(ManagerController::missing);
    }

    private static ResponseStatusException invalid(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Запись не найдена");
    }
}
