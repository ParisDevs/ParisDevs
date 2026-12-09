package com.parisdevs.api.dto;

import com.parisdevs.api.enums.Cargo;

public record ColegaDto(Integer id, String nome, Cargo cargo, String foto) {
}
