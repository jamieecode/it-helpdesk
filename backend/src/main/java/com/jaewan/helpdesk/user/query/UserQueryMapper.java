package com.jaewan.helpdesk.user.query;

import com.jaewan.helpdesk.request.RequestStatus;
import com.jaewan.helpdesk.user.Role;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

// SQL은 resources/mapper/user/UserQueryMapper.xml
@Mapper
public interface UserQueryMapper {

    List<AssigneeOptionResponse> findAssigneeOptions(
        @Param("role") Role role,
        @Param("workStatuses") List<RequestStatus> workStatuses);
}
