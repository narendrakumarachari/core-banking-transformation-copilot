package com.abc.icbtc.notification;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface NotificationRepository extends JpaRepository<Notification, Long> {

    @Query("select n from Notification n where n.recipientUser = :user or n.recipientRole = :role "
            + "order by n.createdAt desc")
    List<Notification> forUser(@Param("user") String user, @Param("role") String role);

    boolean existsByEventKey(String eventKey);

    long countByEventType(String eventType);
}

interface NotificationReadRepository extends JpaRepository<NotificationRead, Long> {

    List<NotificationRead> findByUsernameAndNotificationIdIn(String username, Collection<Long> ids);

    boolean existsByNotificationIdAndUsername(Long notificationId, String username);
}

interface DeliveryLogRepository extends JpaRepository<DeliveryLog, Long> {

    long countByChannelAndStatus(String channel, String status);
}
