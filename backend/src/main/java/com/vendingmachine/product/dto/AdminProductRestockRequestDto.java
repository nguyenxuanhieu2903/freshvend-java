package com.vendingmachine.product.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class AdminProductRestockRequestDto {

    @NotNull(message = "Số lượng nạp thêm không được để trống.")
    @Min(value = 1, message = "Số lượng nạp thêm phải lớn hơn 0.")
    private Integer addedQuantity;

    @Size(max = 255, message = "Ghi chú không được vượt quá 255 ký tự.")
    private String note;

    public AdminProductRestockRequestDto() {
    }

    public AdminProductRestockRequestDto(Integer addedQuantity, String note) {
        this.addedQuantity = addedQuantity;
        this.note = note;
    }

    public Integer getAddedQuantity() {
        return addedQuantity;
    }

    public void setAddedQuantity(Integer addedQuantity) {
        this.addedQuantity = addedQuantity;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
