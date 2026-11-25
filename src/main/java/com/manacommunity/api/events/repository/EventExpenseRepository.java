package com.manacommunity.api.events.repository;

import com.manacommunity.api.events.entity.EventExpense;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EventExpenseRepository extends JpaRepository<EventExpense, Long> {
    List<EventExpense> findByCommunityId(Long communityId);
    List<EventExpense> findByEventId(Long eventId);
}
