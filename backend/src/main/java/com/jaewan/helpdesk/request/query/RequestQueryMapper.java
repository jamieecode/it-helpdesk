package com.jaewan.helpdesk.request.query;

import com.jaewan.helpdesk.request.RequestStatus;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

// 목록 검색 SQL은 resources/mapper/request/RequestQueryMapper.xml (동적 SQL)
@Mapper
public interface RequestQueryMapper {

    List<RequestSummaryResponse> findPage(RequestListQuery query);

    long count(RequestListQuery query);

    List<StatusCount> countByStatus(@Param("statuses") List<RequestStatus> statuses);
}
