package ru.course.store;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/products")
class CatalogController {
    record Product(long id, String name, String category, BigDecimal price, int stock) {}

    private final JdbcClient db;

    CatalogController(JdbcClient db) {
        this.db = db;
    }

    @GetMapping
    List<Product> products(@RequestParam(defaultValue = "") String category,
                           @RequestParam(defaultValue = "") String search,
                           @RequestParam(defaultValue = "false") boolean inStock) {
        return db.sql("""
                select * from product where (:category = '' or category = :category)
                  and strpos(lower(name), lower(:search)) > 0
                  and (not :inStock or stock > 0) order by id
                """).param("category", category).param("search", search).param("inStock", inStock)
                .query(Product.class).list();
    }

    @GetMapping("/{id}")
    Product detail(@PathVariable long id) {
        return db.sql("select * from product where id = ?").param(id).query(Product.class)
                .optional().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Товар не найден"));
    }

    @GetMapping("/{id}/cartridges")
    List<Product> cartridges(@PathVariable long id) {
        detail(id);
        return db.sql("""
                select p.* from product p join compatibility c on p.id = c.cartridge_id
                where c.device_id = ? order by p.id
                """).param(id).query(Product.class).list();
    }
}
