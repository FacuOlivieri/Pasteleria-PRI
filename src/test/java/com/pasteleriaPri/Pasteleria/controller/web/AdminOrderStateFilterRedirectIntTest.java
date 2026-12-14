package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.entity.Order;
import com.pasteleriaPri.Pasteleria.entity.OrderState;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
import com.pasteleriaPri.Pasteleria.service.IEmailService;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import jakarta.mail.MessagingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The state filter survives the detail actions (spec 003, T6: RF-14, RF-16).
 * Separate class: the {@code @MockitoBean} on the mail service gives it its own
 * Spring context, so the list tests keep the real beans and the cached context.
 */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
@ActiveProfiles("test")
@Transactional
public class AdminOrderStateFilterRedirectIntTest {

    private static final String DETAIL = "/pasteleria/admin/order/";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OrderRepository orderRepo;

    @MockitoBean
    private IEmailService emailService;

    private Long id;

    @BeforeEach
    void seed() {
        Order order = new Order();
        order.setOrderDate(LocalDate.of(2026, 3, 1));
        order.setOrderState(OrderState.confirmation);
        order.setRecipientName("Cliente");
        id = orderRepo.save(order).getIdOrder();
    }

    private ResultActions changeState(String newState, String filter) throws Exception {
        var request = post(DETAIL + id + "/state").with(TestAuth.admin()).with(csrf()).param("orderState", newState);
        if (filter != null) request.param("state", filter);
        return mockMvc.perform(request);
    }

    private ResultActions notify(String filter) throws Exception {
        var request = post(DETAIL + id + "/notify").with(TestAuth.admin()).with(csrf());
        if (filter != null) request.param("state", filter);
        return mockMvc.perform(request);
    }

    private OrderState savedState() {
        orderRepo.flush();
        return orderRepo.findById(id).orElseThrow().getOrderState();
    }

    @Test
    void changeStateKeepsTheFilterAndSavesTheNewState() throws Exception {
        changeState("preparation", "preparation").andExpect(redirectedUrl(DETAIL + id + "?state=preparation"))
                .andExpect(flash().attribute("adminMessage", "Estado actualizado."));
        assertThat(savedState()).isEqualTo(OrderState.preparation);
    }

    @Test
    void changeStateKeepsTheFilterWhenTheNewStateDiffers() throws Exception {
        changeState("delivery", "preparation").andExpect(redirectedUrl(DETAIL + id + "?state=preparation"));
        assertThat(savedState()).isEqualTo(OrderState.delivery);
    }

    @Test
    void changeStateWithoutFilterRedirectsWithoutParameter() throws Exception {
        changeState("delivery", null).andExpect(redirectedUrl(DETAIL + id));
        assertThat(savedState()).isEqualTo(OrderState.delivery);
    }

    @Test
    void changeStateDropsInvalidOrHostileFilters() throws Exception {
        changeState("delivery", "inventado").andExpect(redirectedUrl(DETAIL + id));
        changeState("delivery", "<script>alert(1)</script>").andExpect(redirectedUrl(DETAIL + id));
        assertThat(savedState()).isEqualTo(OrderState.delivery);
    }

    @Test
    void notifyKeepsTheFilterWhenTheMailIsSent() throws Exception {
        notify("preparation").andExpect(redirectedUrl(DETAIL + id + "?state=preparation"))
                .andExpect(flash().attribute("adminMessage", "Cliente notificado."))
                .andExpect(flash().attributeCount(1));
    }

    @Test
    void notifyWithoutFilterRedirectsWithoutParameter() throws Exception {
        notify(null).andExpect(redirectedUrl(DETAIL + id))
                .andExpect(flash().attribute("adminMessage", "Cliente notificado."));
    }

    @Test
    void notifyDropsInvalidOrHostileFilters() throws Exception {
        notify("inventado").andExpect(redirectedUrl(DETAIL + id));
        notify("<script>alert(1)</script>").andExpect(redirectedUrl(DETAIL + id));
    }

    @Test
    void notifyKeepsTheFilterAndTheErrorWhenTheMailFails() throws Exception {
        doThrow(new MessagingException("smtp down")).when(emailService).sendOrderStatusUpdate(any(OrderDTO.class));
        notify("preparation").andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(DETAIL + id + "?state=preparation"))
                .andExpect(flash().attribute("adminError", "No se pudo enviar el mail."))
                .andExpect(flash().attributeCount(1));

        doThrow(new RuntimeException("boom")).when(emailService).sendOrderStatusUpdate(any(OrderDTO.class));
        notify(null).andExpect(redirectedUrl(DETAIL + id))
                .andExpect(flash().attribute("adminError", "No se pudo enviar el mail."));
    }
}
