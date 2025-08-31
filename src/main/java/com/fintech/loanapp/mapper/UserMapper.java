package com.fintech.loanapp.mapper;

import com.fintech.loanapp.dto.response.UserDto;
import com.fintech.loanapp.entity.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface UserMapper {
    
    @Mapping(source = "role", target = "role", expression = "java(user.getRole().name())")
    @Mapping(source = "status", target = "status", expression = "java(user.getStatus().name())")
    UserDto toDto(User user);
}