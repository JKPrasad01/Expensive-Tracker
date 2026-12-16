package com.expensetracker.mapper;


import com.expensetracker.dto.resource.ResourceCreateRequest;
import com.expensetracker.dto.resource.ResourceCreateResponse;
import com.expensetracker.entity.Resource;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface ResourceMapper {

    @Mapping(target = "active", ignore = true)
    @Mapping(target = "parent", ignore = true)
    @Mapping(target = "children", ignore = true)
    Resource createRequestToEntity(ResourceCreateRequest request);

    @Mapping(target = "parentId", source = "parent.id")
    ResourceCreateResponse toCreateResponse(Resource resource);

}
