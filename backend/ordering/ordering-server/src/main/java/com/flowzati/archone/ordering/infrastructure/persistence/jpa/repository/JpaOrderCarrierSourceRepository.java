package com.flowzati.archone.ordering.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.ordering.infrastructure.persistence.jpa.model.OrderCarrierSourceEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** 來源是唯讀 view：只用查詢，entity 標了 {@code @Immutable}，資料庫也不接受寫入。 */
public interface JpaOrderCarrierSourceRepository extends JpaRepository<OrderCarrierSourceEntity, UUID> {}
