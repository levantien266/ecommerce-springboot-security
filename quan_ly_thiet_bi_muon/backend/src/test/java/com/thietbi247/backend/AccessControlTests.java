package com.thietbi247.backend;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.request.ReturnDeviceRequest;
import com.thietbi247.backend.dto.responsitory.HistoryResponse;
import com.thietbi247.backend.entity.History;
import com.thietbi247.backend.entity.Approval;
import com.thietbi247.backend.entity.Notification;
import com.thietbi247.backend.entity.RequestBorrow;
import com.thietbi247.backend.entity.User;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.repository.*;
import com.thietbi247.backend.service.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class AccessControlTests {
    @Autowired UserRepository users;
    @Autowired NotificationRepository notifications;
    @Autowired RequestBorrowRepository borrows;
    @Autowired HistoryRepository histories;
    @Autowired ApprovalRepository approvalRepository;
    @Autowired NotificationService notificationService;
    @Autowired RequestBorrowService borrowService;
    @Autowired ReturnDeviceService returns;
    @Autowired HistoryService history;
    @Autowired ApprovalService approvals;

    User owner;
    User other;

    User employee() {
        String name = UUID.randomUUID().toString();
        return users.saveAndFlush(User.builder().userName(name).email(name + "@example.org").build());
    }

    @BeforeEach
    void setUp() {
        owner = employee();
        other = employee();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(owner.getUserName(), null,
                        List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE"))));
    }

    @AfterEach
    void clearPrincipal() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void personalHistoryContainsOnlyOwnedEntries() {
        History own = histories.save(History.builder().user(owner)
                .approval(approvalRepository.save(Approval.builder().build())).build());
        histories.saveAndFlush(History.builder().user(other).build());
        assertThat(history.getInfo()).extracting(HistoryResponse::getId).containsExactly(own.getId());
    }

    @Test
    void notificationDeletionIsOwnerScoped() {
        Notification own = notifications.save(Notification.builder().user(owner).build());
        Notification foreign = notifications.saveAndFlush(Notification.builder().user(other).build());
        notificationService.deleteNotification(own.getId());
        assertThat(notifications.existsById(own.getId())).isFalse();
        assertThatThrownBy(() -> notificationService.deleteNotification(foreign.getId()))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getError()).isEqualTo(ErrorCode.NOTIFICATION_NOT_EXISTS));
        assertThat(notifications.existsById(foreign.getId())).isTrue();
    }

    @Test
    void borrowDeletionIsOwnerScoped() {
        RequestBorrow own = borrows.save(RequestBorrow.builder().user(owner).build());
        RequestBorrow foreign = borrows.saveAndFlush(RequestBorrow.builder().user(other).build());
        borrowService.deleteRequestBorrow(own.getId());
        assertThat(borrows.existsById(own.getId())).isFalse();
        assertThatThrownBy(() -> borrowService.deleteRequestBorrow(foreign.getId()))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getError()).isEqualTo(ErrorCode.REQUEST_BORROW_NOT_EXISTS));
        assertThat(borrows.existsById(foreign.getId())).isTrue();
    }

    @Test
    void returnRequiresOwnershipBeforeApprovalLookup() {
        RequestBorrow foreign = borrows.saveAndFlush(RequestBorrow.builder().user(other).build());
        var request = ReturnDeviceRequest.builder().requestBorrow_id(foreign.getId()).build();
        assertThatThrownBy(() -> returns.createReturnDevice(request))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getError()).isEqualTo(ErrorCode.REQUEST_BORROW_NOT_EXISTS));
    }

    @Test
    void employeeCannotPerformAdministrativeOperations() {
        assertThatThrownBy(approvals::getAll).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> approvals.updateApproval(null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(history::getAll).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(returns::getAllReturnDevice).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(returns::deleteAll).isInstanceOf(AccessDeniedException.class);
    }
}
