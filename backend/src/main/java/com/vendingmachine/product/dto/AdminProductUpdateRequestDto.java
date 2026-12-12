package com.vendingmachine.product.dto;

import jakarta.validation.constraints.Min;

public class AdminProductUpdateRequestDto {

    @Min(value = 1000, message = "Giá bán tối thiểu là 1.000 VND.")
    private Integer priceVnd;

    @Min(value = 0, message = "Tồn kho không được âm.")
    private Integer stockQuantity;

    private Boolean active;

    public AdminProductUpdateRequestDto() {
    }

    public AdminProductUpdateRequestDto(Integer priceVnd, Integer stockQuantity, Boolean active) {
        this.priceVnd = priceVnd;
        this.stockQuantity = stockQuantity;
        this.active = active;
    }

    public Integer getPriceVnd() {
        return priceVnd;
    }

    public void setPriceVnd(Integer priceVnd) {
        this.priceVnd = priceVnd;
    }

    public Integer getStockQuantity() {
        return stockQuantity;
    }

    public void setStockQuantity(Integer stockQuantity) {
        this.stockQuantity = stockQuantity;
    }

    public Boolean getActive() {
        return active;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }
}
