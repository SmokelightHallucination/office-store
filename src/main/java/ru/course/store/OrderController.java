package ru.course.store;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
class OrderController {
    record Item(long productId, int quantity) {}
    record Request(String customerName, String phone, List<Item> items, UUID checkoutKey) {}
    record Receipt(UUID id, String status, BigDecimal total) {}

    private final OrderService orders;

    OrderController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping
    ResponseEntity<Receipt> checkout(@RequestBody Request request) {
        Receipt receipt = orders.checkout(request);
        return ResponseEntity.created(URI.create("/api/orders/" + receipt.id())).body(receipt);
    }

    @GetMapping("/{id}")
    Receipt receipt(@PathVariable UUID id) {
        return orders.receipt(id);
    }
}
