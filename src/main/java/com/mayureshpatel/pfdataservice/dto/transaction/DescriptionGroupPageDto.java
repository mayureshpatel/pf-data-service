package com.mayureshpatel.pfdataservice.dto.transaction;

import org.springframework.data.web.PagedModel;

import java.util.List;

public record DescriptionGroupPageDto(
        List<DescriptionGroupDto> content,
        PagedModel.PageMetadata page,
        long unlinkedDescriptionCount
) {
}
