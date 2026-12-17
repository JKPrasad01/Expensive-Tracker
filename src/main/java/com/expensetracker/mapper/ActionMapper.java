package com.expensetracker.mapper;

import com.expensetracker.dto.CreateActionRequest;
import com.expensetracker.dto.CreateActionResponse;
import com.expensetracker.entity.Action;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface ActionMapper {

    CreateActionResponse entityToCreateActionResponse(Action action);

    @Mapping(target = "actionKey", ignore = true)
    Action createActionRequestToEntity(CreateActionRequest createActionRequest);
}