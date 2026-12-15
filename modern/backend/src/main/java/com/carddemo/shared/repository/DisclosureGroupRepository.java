package com.carddemo.shared.repository;

import com.carddemo.shared.entity.DisclosureGroup;
import com.carddemo.shared.entity.DisclosureGroupId;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DisclosureGroupRepository
        extends JpaRepository<DisclosureGroup, DisclosureGroupId> {
    List<DisclosureGroup> findByIdAcctGroupId(String acctGroupId);
}
