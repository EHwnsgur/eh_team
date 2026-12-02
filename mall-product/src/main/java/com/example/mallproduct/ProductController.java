package com.example.mallproduct;

import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;

    private final InventoryService inventoryService;

    /** 상품 목록 + 옵션별 재고 */
    @GetMapping
    public List<ProductResponse> list() {
        return inventoryService.findAllProducts().stream()
                .map(this::toResponse)
                .toList();
    }

    @GetMapping("/{productId}")
    public ProductResponse get(@PathVariable String productId) {
        return toResponse(findProductOrThrow(productId));
    }

    /** 상품 등록 (옵션 포함). 이미지는 등록 후 /{productId}/image 로 따로 올린다. */
    @PostMapping
    public ProductResponse register(@RequestBody ProductRequest request) {
        if (request.productId() == null || request.productId().isBlank() || request.name() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "productId, name are required");
        }
        Product product = new Product(request.productId().trim(), request.name(), request.category(),
                request.price(), request.description());
        // 같은 ID로 다시 등록해도 기존 이미지는 유지
        inventoryService.findProduct(product.getProductId())
                .ifPresent(existing -> product.setImageVersion(existing.getImageVersion()));
        List<InventoryItem> options = request.options() == null ? List.of() : request.options().stream()
                .map(o -> new InventoryItem(null, product.getProductId(), o.size(), o.color(),
                        Math.max(o.quantity(), 0), LocalDateTime.now()))
                .toList();
        return toResponse(inventoryService.registerProduct(product, options));
    }

    /** 상품 이미지 등록/변경 (multipart, 필드명 file) */
    @PostMapping(value = "/{productId}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProductResponse uploadImage(@PathVariable String productId, @RequestParam("file") MultipartFile file) {
        findProductOrThrow(productId);
        String contentType = file.getContentType();
        if (file.isEmpty() || contentType == null || !contentType.startsWith("image/")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "image file is required");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "image must be 5MB or smaller");
        }
        try {
            return toResponse(inventoryService.saveImage(productId, contentType, file.getBytes()));
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "cannot read image file", ex);
        }
    }

    /** 상품 이미지 조회. 다른 서비스 화면(쇼핑, 재입고 알림)도 이 주소를 img src로 사용 */
    @GetMapping("/{productId}/image")
    public ResponseEntity<byte[]> image(@PathVariable String productId) {
        ProductImage image = inventoryService.findImage(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "image not found: " + productId));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)))
                .body(image.getData());
    }

    private Product findProductOrThrow(String productId) {
        return inventoryService.findProduct(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "product not found: " + productId));
    }

    private ProductResponse toResponse(Product product) {
        List<OptionResponse> options = inventoryService.optionsOf(product.getProductId()).stream()
                .map(i -> new OptionResponse(i.getOptionId(), i.getSize(), i.getColor(), i.getQuantity()))
                .toList();
        return new ProductResponse(product.getProductId(), product.getName(), product.getCategory(),
                product.getPrice(), product.getDescription(), product.getImageVersion(), options);
    }

    public record OptionResponse(String optionId, String size, String color, int quantity) {
    }

    /** imageVersion이 null이면 이미지 없음. 있으면 /api/products/{productId}/image?v={imageVersion} */
    public record ProductResponse(String productId, String name, String category, int price,
                                  String description, Long imageVersion, List<OptionResponse> options) {
    }

    public record OptionRequest(String size, String color, int quantity) {
    }

    public record ProductRequest(String productId, String name, String category, int price,
                                 String description, List<OptionRequest> options) {
    }
}
