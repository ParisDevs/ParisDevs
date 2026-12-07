package com.parisdevs.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "EmailRequest", description = "E-mail informado no pedido de recuperação de senha")
public class EmailRequestDto {

    @Schema(description = "E-mail da conta", example = "carlos@techsolutions.com")
    private String email;

    public EmailRequestDto() {
    }

    public EmailRequestDto(String email) {
        this.email = email;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }
}
