package com.jaewan.helpdesk.request;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequestTypeRepository extends JpaRepository<RequestType, Long> {

    List<RequestType> findAllByOrderBySortOrderAscIdAsc();
}
