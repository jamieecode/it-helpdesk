package com.jaewan.helpdesk.request;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter 
@Entity
@Table (
    name = "request_type",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_request_type_code",
            columnNames = "code"
        )
    }
)

@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RequestType {
  @Id 
  @GeneratedValue(strategy = GenerationType.IDENTITY)private Long id;

    @Column(name = "code", nullable = false, length = 30)
    private String code;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Column(name = "approval_required", nullable = false)
    private boolean approvalRequired; // boolean: true, false Boolean: true, false, null

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}
