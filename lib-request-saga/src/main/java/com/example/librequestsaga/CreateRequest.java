package com.example.librequestsaga;

import lombok.Data;

@Data
public class CreateRequest {
    private String isbn;
    private String title;
    private String author;
    private String publisher;
    private Integer price;
    private String applicantName;
    private String contact;
    private String reason;
}
