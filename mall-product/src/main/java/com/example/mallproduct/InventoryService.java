package com.example.mallproduct;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final ProductRepository productRepository;
    private final StockProducer stockProducer;
    private final SagaEventLogRepository sagaEventLogRepository;
    private final ProductImageRepository productImageRepository;

    @PostConstruct
    public void init() {
        // 상품 9종 + 사이즈/색상 옵션 초기 데이터 (이미 있으면 건너뜀)
        initProductIfMissing("TS100", "베이직 반팔 티셔츠", "TOP", 19000, "면 100% 데일리 반팔");
        initOptionIfMissing("TS100", "S", "BLACK", 5);
        initOptionIfMissing("TS100", "M", "BLACK", 10);
        initOptionIfMissing("TS100", "L", "BLACK", 0);
        initOptionIfMissing("TS100", "S", "WHITE", 3);
        initOptionIfMissing("TS100", "M", "WHITE", 0);
        initOptionIfMissing("TS100", "L", "WHITE", 8);

        initProductIfMissing("HD200", "오버핏 후드 집업", "TOP", 39000, "기모 안감 오버핏 후드");
        initOptionIfMissing("HD200", "M", "GRAY", 4);
        initOptionIfMissing("HD200", "L", "GRAY", 0);
        initOptionIfMissing("HD200", "M", "NAVY", 6);
        initOptionIfMissing("HD200", "L", "NAVY", 2);

        initProductIfMissing("JN300", "와이드 데님 팬츠", "BOTTOM", 45000, "워싱 와이드 핏 청바지");
        initOptionIfMissing("JN300", "28", "BLUE", 3);
        initOptionIfMissing("JN300", "30", "BLUE", 0);
        initOptionIfMissing("JN300", "32", "BLUE", 5);

        initProductIfMissing("SH400", "옥스포드 레귤러 셔츠", "TOP", 32000, "탄탄한 옥스포드 원단의 기본 셔츠");
        initOptionIfMissing("SH400", "S", "WHITE", 4);
        initOptionIfMissing("SH400", "M", "WHITE", 0);
        initOptionIfMissing("SH400", "L", "WHITE", 6);
        initOptionIfMissing("SH400", "S", "SKY", 2);
        initOptionIfMissing("SH400", "M", "SKY", 5);
        initOptionIfMissing("SH400", "L", "SKY", 0);

        initProductIfMissing("KN500", "케이블 라운드 니트", "TOP", 42000, "도톰한 케이블 짜임 니트");
        initOptionIfMissing("KN500", "M", "IVORY", 3);
        initOptionIfMissing("KN500", "L", "IVORY", 0);
        initOptionIfMissing("KN500", "M", "CHARCOAL", 5);
        initOptionIfMissing("KN500", "L", "CHARCOAL", 1);

        initProductIfMissing("SL600", "세미와이드 슬랙스", "BOTTOM", 36000, "구김이 적은 데일리 슬랙스");
        initOptionIfMissing("SL600", "28", "BLACK", 5);
        initOptionIfMissing("SL600", "30", "BLACK", 2);
        initOptionIfMissing("SL600", "32", "BLACK", 0);
        initOptionIfMissing("SL600", "28", "BEIGE", 0);
        initOptionIfMissing("SL600", "30", "BEIGE", 4);
        initOptionIfMissing("SL600", "32", "BEIGE", 3);

        initProductIfMissing("SK700", "플리츠 롱 스커트", "BOTTOM", 29000, "찰랑이는 플리츠 롱 스커트");
        initOptionIfMissing("SK700", "S", "BLACK", 3);
        initOptionIfMissing("SK700", "M", "BLACK", 0);
        initOptionIfMissing("SK700", "S", "KHAKI", 0);
        initOptionIfMissing("SK700", "M", "KHAKI", 2);

        initProductIfMissing("JK800", "경량 패딩 점퍼", "OUTER", 49000, "가볍고 따뜻한 경량 패딩");
        initOptionIfMissing("JK800", "M", "BLACK", 2);
        initOptionIfMissing("JK800", "L", "BLACK", 0);
        initOptionIfMissing("JK800", "M", "NAVY", 4);
        initOptionIfMissing("JK800", "L", "NAVY", 3);

        initProductIfMissing("CD900", "울 블렌드 니트 가디건", "OUTER", 39000, "어디에나 걸치기 좋은 가디건");
        initOptionIfMissing("CD900", "FREE", "GRAY", 6);
        initOptionIfMissing("CD900", "FREE", "BROWN", 0);
        initOptionIfMissing("CD900", "FREE", "IVORY", 2);
    }

    public static String optionIdOf(String productId, String size, String color) {
        return productId + "-" + size + "-" + color;
    }

    @Transactional
    public boolean reserve(String optionId, int quantity) {
        Optional<InventoryItem> found = inventoryRepository.findById(optionId);
        if (found.isEmpty()) {
            return false;
        }
        InventoryItem item = found.get();

        int current = item.getQuantity();
        if (current < quantity) {
            return false;
        }

        item.setQuantity(current - quantity);
        item.setUpdatedAt(LocalDateTime.now());
        inventoryRepository.save(item);
        return true;
    }

    /** 보상 트랜잭션: 주문 취소 시 차감했던 재고 복구 */
    @Transactional
    public void release(String optionId, int quantity) {
        InventoryItem item = inventoryRepository.findById(optionId).orElse(null);
        if (item == null) {
            return;
        }
        changeQuantity(item, item.getQuantity() + quantity);
    }

    /** 관리자 입고: 기존 수량에 더함 */
    @Transactional
    public InventoryItem restock(String optionId, int addQuantity) {
        InventoryItem item = inventoryRepository.findById(optionId)
                .orElseThrow(() -> new IllegalArgumentException("option not found: " + optionId));
        return changeQuantity(item, item.getQuantity() + addQuantity);
    }

    /** 관리자 수량 직접 수정 */
    @Transactional
    public InventoryItem upsert(String optionId, int quantity) {
        InventoryItem item = inventoryRepository.findById(optionId)
                .orElseThrow(() -> new IllegalArgumentException("option not found: " + optionId));
        return changeQuantity(item, quantity);
    }

    @Transactional
    public Product registerProduct(Product product, List<InventoryItem> options) {
        Product saved = productRepository.save(product);
        for (InventoryItem option : options) {
            String optionId = optionIdOf(saved.getProductId(), option.getSize(), option.getColor());
            Optional<InventoryItem> existing = inventoryRepository.findById(optionId);
            if (existing.isPresent()) {
                changeQuantity(existing.get(), option.getQuantity());
            } else {
                inventoryRepository.save(new InventoryItem(optionId, saved.getProductId(), option.getSize(),
                        option.getColor(), option.getQuantity(), LocalDateTime.now()));
            }
        }
        return saved;
    }

    /**
     * 수량 변경 공통 처리.
     * 품절(0) → 입고(1 이상)로 바뀌면 StockRestocked 이벤트를 발행해 재입고 알림 서비스가 받도록 한다.
     */
    private InventoryItem changeQuantity(InventoryItem item, int newQuantity) {
        int before = item.getQuantity();
        item.setQuantity(newQuantity);
        item.setUpdatedAt(LocalDateTime.now());
        InventoryItem saved = inventoryRepository.save(item);

        if (before <= 0 && newQuantity > 0) {
            SagaEvent event = new SagaEvent(
                    "StockRestocked",
                    null,
                    saved.getProductId(),
                    saved.getOptionId(),
                    newQuantity,
                    null,
                    "재입고"
            );
            stockProducer.publish(event);
            sagaEventLogRepository.save(SagaEventLog.from(event));
            log.info("[PRODUCT] restocked optionId={} quantity={}", saved.getOptionId(), newQuantity);
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public Map<String, Integer> currentStock() {
        Map<String, Integer> result = new LinkedHashMap<>();
        List<InventoryItem> items = inventoryRepository.findAllByOrderByOptionIdAsc();
        for (InventoryItem item : items) {
            result.put(item.getOptionId(), item.getQuantity());
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<InventoryItem> currentStockItems() {
        return inventoryRepository.findAllByOrderByOptionIdAsc();
    }

    @Transactional(readOnly = true)
    public List<InventoryItem> optionsOf(String productId) {
        return inventoryRepository.findAllByProductIdOrderByOptionIdAsc(productId);
    }

    @Transactional(readOnly = true)
    public Optional<InventoryItem> getInventoryItem(String optionId) {
        return inventoryRepository.findById(optionId);
    }

    @Transactional(readOnly = true)
    public List<Product> findAllProducts() {
        return productRepository.findAllByOrderByProductIdAsc();
    }

    @Transactional(readOnly = true)
    public Optional<Product> findProduct(String productId) {
        return productRepository.findById(productId);
    }

    @Transactional
    public Product saveImage(String productId, String contentType, byte[] data) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("product not found: " + productId));
        productImageRepository.save(new ProductImage(productId, contentType, data));
        product.setImageVersion(System.currentTimeMillis());
        return productRepository.save(product);
    }

    @Transactional(readOnly = true)
    public Optional<ProductImage> findImage(String productId) {
        return productImageRepository.findById(productId);
    }

    private void initProductIfMissing(String productId, String name, String category, int price, String description) {
        if (productRepository.existsById(productId)) {
            return;
        }
        productRepository.save(new Product(productId, name, category, price, description));
    }

    private void initOptionIfMissing(String productId, String size, String color, int quantity) {
        String optionId = optionIdOf(productId, size, color);
        if (inventoryRepository.existsById(optionId)) {
            return;
        }
        inventoryRepository.save(new InventoryItem(optionId, productId, size, color, quantity, LocalDateTime.now()));
    }
}
