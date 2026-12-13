package com.example.mallrestockalert;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/** 운영자가 입력한 옵션별 재입고 예정일 */
@Entity
@Table(name = "restock_plans")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RestockPlan {

    @Id
    @Column(name = "option_id", length = 100)
    private String optionId;

    @Column(name = "expected_date")
    private LocalDate expectedDate;
}
