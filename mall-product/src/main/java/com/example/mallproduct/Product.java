package com.example.mallproduct;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "products")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Product {

    @Id
    @Column(name = "product_id", nullable = false, length = 100)
    private String productId;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "category", length = 50)
    private String category;

    @Column(name = "price", nullable = false)
    private int price;

    @Column(name = "description", length = 500)
    private String description;

    /** 이미지가 등록/변경된 시각(ms). null이면 이미지 없음. 화면에서 캐시 무효화용으로도 사용 */
    @Column(name = "image_version")
    private Long imageVersion;

    public Product(String productId, String name, String category, int price, String description) {
        this(productId, name, category, price, description, null);
    }
}
