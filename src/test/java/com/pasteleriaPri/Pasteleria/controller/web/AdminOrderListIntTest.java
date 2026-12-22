package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.entity.Order;
import com.pasteleriaPri.Pasteleria.entity.OrderState;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Admin order list: newest first, filter by state (spec 003, T3).
 * Rows are seeded out of the expected order, two on the same day.
 */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
@ActiveProfiles("test")
@Transactional
public class AdminOrderListIntTest {

    private static final String LIST = "/pasteleria/admin/order";
    private static final String NAV = "<nav aria-label=\"Filtrar pedidos por estado\"";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OrderRepository orderRepo;

    // Expected order: sameDayLater, sameDayEarlier, old, oldest
    private Long oldest;        // 2026-02-01, preparation
    private Long old;           // 2026-03-01, confirmation
    private Long sameDayEarlier; // 2026-03-05, preparation (lower id)
    private Long sameDayLater;  // 2026-03-05, delivery (higher id)

    @BeforeEach
    void seed() {
        // The database is shared: leftovers from other classes could push these rows to page 2.
        emptyTheDatabase();
        old = save(LocalDate.of(2026, 3, 1), OrderState.confirmation);
        sameDayEarlier = save(LocalDate.of(2026, 3, 5), OrderState.preparation);
        oldest = save(LocalDate.of(2026, 2, 1), OrderState.preparation);
        sameDayLater = save(LocalDate.of(2026, 3, 5), OrderState.delivery);
    }

    private Long save(LocalDate date, OrderState state) {
        Order order = new Order();
        order.setOrderDate(date);
        order.setOrderState(state);
        order.setRecipientName("Cliente");
        return orderRepo.save(order).getIdOrder();
    }

    private MvcResult list(String query) throws Exception {
        return mockMvc.perform(get(LIST + query).with(TestAuth.admin())).andReturn();
    }

    /** Ids shown, restricted to the ones this test seeded (the database is shared). */
    @SuppressWarnings("unchecked")
    private List<Long> seededIds(MvcResult result) {
        List<OrderDTO> orders = (List<OrderDTO>) result.getModelAndView().getModel().get("orders");
        List<Long> mine = List.of(oldest, old, sameDayEarlier, sameDayLater);
        return orders.stream().map(OrderDTO::getIdOrderDTO).filter(mine::contains).toList();
    }

    private static String html(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString();
    }

    private static String navOf(String html) {
        int start = html.indexOf(NAV);
        assertThat(start).as("nav present").isNotNegative();
        return html.substring(start, html.indexOf("</nav>", start));
    }

    /** The opening tag of the nav link whose text is {@code label}. */
    private static String linkTag(String nav, String label) {
        Matcher m = Pattern.compile("<a\\b[^>]*>\\s*" + Pattern.quote(label) + "\\s*</a>").matcher(nav);
        assertThat(m.find()).as("link " + label).isTrue();
        return m.group();
    }

    @Test
    void listsNewestFirstWithHigherIdFirstOnSameDate() throws Exception {
        assertThat(seededIds(list(""))).containsExactly(sameDayLater, sameDayEarlier, old, oldest);
    }

    @Test
    void keepsTheSameOrderWithAFilter() throws Exception {
        assertThat(seededIds(list("?state=preparation"))).containsExactly(sameDayEarlier, oldest);
    }

    @Test
    void filterBringsOnlyThatState() throws Exception {
        MvcResult result = list("?state=delivery");
        assertThat(seededIds(result)).containsExactly(sameDayLater);
        @SuppressWarnings("unchecked")
        List<OrderDTO> shown = (List<OrderDTO>) result.getModelAndView().getModel().get("orders");
        assertThat(shown).allMatch(o -> o.getOrderStateDTO() == OrderState.delivery);
    }

    @Test
    void noParameterAndBlankParameterBringEverything() throws Exception {
        List<Long> all = List.of(sameDayLater, sameDayEarlier, old, oldest);
        assertThat(seededIds(list(""))).containsExactlyElementsOf(all);
        assertThat(seededIds(list("?state="))).containsExactlyElementsOf(all);
        assertThat(seededIds(list("?state=%20%20"))).containsExactlyElementsOf(all);
    }

    @Test
    void navHasAllOptionsWithLabels() throws Exception {
        String nav = navOf(html(list("")));
        for (String label : List.of("Todos", "Confirmado", "En preparación", "Listo para salir", "En camino", "Entregado")) {
            assertThat(nav).contains(label);
        }
    }

    @Test
    void navIsVisibleEvenWhenFilteringAnEmptyState() throws Exception {
        // received has no seeded orders; the nav must not depend on having rows.
        assertThat(html(list("?state=received"))).contains(NAV);
    }

    @Test
    void navLinksPointAtTheFilterAddresses() throws Exception {
        String nav = navOf(html(list("")));
        assertThat(linkTag(nav, "Todos")).contains("href=\"" + LIST + "\"");
        assertThat(linkTag(nav, "Confirmado")).contains("href=\"" + LIST + "?state=confirmation\"");
        assertThat(linkTag(nav, "En preparación")).contains("href=\"" + LIST + "?state=preparation\"");
        assertThat(linkTag(nav, "Listo para salir")).contains("href=\"" + LIST + "?state=output\"");
        assertThat(linkTag(nav, "En camino")).contains("href=\"" + LIST + "?state=delivery\"");
        assertThat(linkTag(nav, "Entregado")).contains("href=\"" + LIST + "?state=received\"");
    }

    @Test
    void activeFilterLineShowsOnlyWithAFilter() throws Exception {
        assertThat(html(list("?state=preparation"))).contains("Filtro activo: En preparación");
        assertThat(html(list(""))).doesNotContain("Filtro activo");
    }

    @Test
    void ariaCurrentMarksOnlyTheActiveOption() throws Exception {
        String filtered = navOf(html(list("?state=preparation")));
        assertThat(linkTag(filtered, "En preparación")).contains("aria-current=\"true\"").contains("btn--primary");
        assertThat(filtered.split("aria-current", -1)).hasSize(2);
        assertThat(linkTag(filtered, "Todos")).doesNotContain("aria-current").contains("btn--outline");
        assertThat(linkTag(filtered, "Entregado")).doesNotContain("aria-current").contains("btn--outline");

        String all = navOf(html(list("")));
        assertThat(linkTag(all, "Todos")).contains("aria-current=\"true\"").contains("btn--primary");
        assertThat(all.split("aria-current", -1)).hasSize(2);
    }

    @Test
    void twoIdenticalRequestsGiveTheSameResult() throws Exception {
        MvcResult first = list("?state=preparation");
        MvcResult second = list("?state=preparation");
        assertThat(seededIds(second)).isEqualTo(seededIds(first));
        assertThat(withoutCsrfToken(html(second))).isEqualTo(withoutCsrfToken(html(first)));
    }

    /** The CSRF token changes on every request (meta tag and logout form), so it is not part of "same result". */
    private static String withoutCsrfToken(String html) {
        return html.replaceAll("<(meta|input)[^>]*_csrf[^>]*>", "");
    }

    // ---- T4: empty states and invalid filter (RF-10, RF-11, RF-12) ----

    private static final String NO_ORDERS_AT_ALL = "Todavía no hay pedidos";
    private static final String NO_ORDERS_IN_STATE = "No hay pedidos en este estado";
    private static final String INVALID_NOTICE = "Ese estado no existe. Se muestran todos los pedidos.";

    /** Rolled back with the test transaction, so other classes keep their data. */
    private void emptyTheDatabase() {
        orderRepo.deleteAll();
        orderRepo.flush();
    }

    @Test
    void emptyStateOfAFilterIsDifferentFromNoOrdersAtAll() throws Exception {
        String page = html(list("?state=received"));
        assertThat(page).contains(NO_ORDERS_IN_STATE)
                .contains("Elige otro estado o vuelve a ver todos los pedidos.")
                .contains(NAV)
                .doesNotContain(NO_ORDERS_AT_ALL)
                .doesNotContain("<table");
    }

    @Test
    void noOrdersAtAllShowsTheGeneralMessageWithAndWithoutFilter() throws Exception {
        emptyTheDatabase();
        for (String query : List.of("", "?state=received")) {
            String page = html(list(query));
            assertThat(page).as(query).contains(NO_ORDERS_AT_ALL).doesNotContain(NO_ORDERS_IN_STATE);
        }
    }

    @Test
    void invalidStateShowsNoticeAndEveryOrder() throws Exception {
        MvcResult result = list("?state=inventado");
        String page = html(result);
        assertThat(page).contains(INVALID_NOTICE).doesNotContain("Filtro activo").doesNotContain("inventado");
        assertThat(seededIds(result)).containsExactly(sameDayLater, sameDayEarlier, old, oldest);
        assertThat(linkTag(navOf(page), "Todos")).contains("aria-current=\"true\"");
        assertThat(html(list(""))).doesNotContain(INVALID_NOTICE);
    }

    @Test
    void invalidStateWithNoOrdersShowsNoticeAndGeneralEmptyState() throws Exception {
        emptyTheDatabase();
        assertThat(html(list("?state=inventado"))).contains(INVALID_NOTICE).contains(NO_ORDERS_AT_ALL);
    }

    @Test
    void invalidStateIsNotReflected() throws Exception {
        assertThat(html(list("?state=%3Cscript%3Ealert(1)%3C%2Fscript%3E")))
                .doesNotContain("<script>alert").doesNotContain("alert(1)");
    }

    // ---- Pagination ----

    private static final String PAGES_NAV = "<nav aria-label=\"Páginas de pedidos\"";

    /** 17 more in preparation on top of the 4 seeded: 21 orders in total, 19 in preparation. */
    private void seedUntilTwentyOne() {
        for (int i = 0; i < 17; i++) save(LocalDate.of(2026, 4, 1), OrderState.preparation);
    }

    @SuppressWarnings("unchecked")
    private static List<OrderDTO> shown(MvcResult result) {
        return (List<OrderDTO>) result.getModelAndView().getModel().get("orders");
    }

    private static String pagesNavOf(String html) {
        int start = html.indexOf(PAGES_NAV);
        assertThat(start).as("pages nav present").isNotNegative();
        return html.substring(start, html.indexOf("</nav>", start));
    }

    @Test
    void twentyOneOrdersSpanTwoPages() throws Exception {
        seedUntilTwentyOne();
        MvcResult first = list("");
        assertThat(shown(first)).hasSize(20);
        assertThat(seededIds(first)).containsExactly(sameDayLater, sameDayEarlier, old);
        assertThat(shown(list("?page=2"))).extracting(OrderDTO::getIdOrderDTO).containsExactly(oldest);
    }

    @Test
    void pageLinksOmitTheOneThatDoesNotApply() throws Exception {
        seedUntilTwentyOne();
        String first = pagesNavOf(html(list("")));
        assertThat(first).contains("Página 1 de 2").doesNotContain("Anterior");
        assertThat(linkTag(first, "Siguiente")).contains("href=\"" + LIST + "?page=2\"");

        String last = pagesNavOf(html(list("?page=2")));
        assertThat(last).contains("Página 2 de 2").doesNotContain("Siguiente");
        assertThat(linkTag(last, "Anterior")).contains("href=\"" + LIST + "?page=1\"");
    }

    @Test
    void pageLinksKeepTheFilterAndFilterLinksGoBackToPageOne() throws Exception {
        seedUntilTwentyOne();
        save(LocalDate.of(2026, 4, 1), OrderState.preparation);
        save(LocalDate.of(2026, 4, 1), OrderState.preparation);

        String first = html(list("?state=preparation"));
        assertThat(linkTag(pagesNavOf(first), "Siguiente"))
                .contains("href=\"" + LIST + "?state=preparation&amp;page=2\"");

        String last = html(list("?state=preparation&page=2"));
        assertThat(linkTag(pagesNavOf(last), "Anterior"))
                .contains("href=\"" + LIST + "?state=preparation&amp;page=1\"");
        assertThat(navOf(last)).doesNotContain("page=");
    }

    @Test
    void noPagesNavWithASinglePageOrNoOrders() throws Exception {
        assertThat(html(list(""))).doesNotContain(PAGES_NAV);
        seedUntilTwentyOne();
        // 21 orders in total, but this filter fits in one page.
        assertThat(html(list("?state=preparation"))).doesNotContain(PAGES_NAV);
        emptyTheDatabase();
        assertThat(html(list("?page=3"))).contains(NO_ORDERS_AT_ALL).doesNotContain(PAGES_NAV);
    }

    @Test
    void pageOutOfRangeShowsTheNearestOne() throws Exception {
        seedUntilTwentyOne();
        for (String page : List.of("0", "-3")) {
            assertThat(pagesNavOf(html(list("?page=" + page)))).as(page).contains("Página 1 de 2");
        }
        for (String page : List.of("3", "2147483647")) {
            MvcResult result = list("?page=" + page);
            assertThat(pagesNavOf(html(result))).as(page).contains("Página 2 de 2");
            assertThat(seededIds(result)).as(page).containsExactly(oldest);
        }
        assertThat(shown(list("?state=preparation&page=99"))).hasSize(19)
                .allMatch(o -> o.getOrderStateDTO() == OrderState.preparation);
    }

    @Test
    void pageThatIsNotANumberIs400() throws Exception {
        assertThat(list("?page=abc").getResponse().getStatus()).isEqualTo(400);
    }

    // ---- T5: the filter survives list -> detail (RF-13, RF-15, RF-16) ----

    private String detail(Long id, String query) throws Exception {
        return html(mockMvc.perform(get(LIST + "/" + id + query).with(TestAuth.admin())).andReturn());
    }

    private static List<String> hrefsToDetail(String page, Long id) {
        Matcher m = Pattern.compile("href=\"(" + Pattern.quote(LIST + "/" + id) + "[^\"]*)\"").matcher(page);
        List<String> found = new java.util.ArrayList<>();
        while (m.find()) found.add(m.group(1));
        return found;
    }

    private static String backLinkTag(String page) {
        Matcher m = Pattern.compile("<a\\b[^>]*>[^<]*Volver a pedidos\\s*</a>").matcher(page);
        assertThat(m.find()).as("back link").isTrue();
        return m.group();
    }

    private static List<String> formsOf(String page) {
        Matcher m = Pattern.compile("<form\\b.*?</form>", Pattern.DOTALL).matcher(page);
        List<String> forms = new java.util.ArrayList<>();
        while (m.find()) if (m.group().contains(LIST + "/")) forms.add(m.group()); // skips the logout form
        return forms;
    }

    private static final String HIDDEN_PREPARATION = "<input type=\"hidden\" name=\"state\" value=\"preparation\"";

    @Test
    void viewLinksCarryTheFilterOnlyWhenThereIsOne() throws Exception {
        String filtered = html(list("?state=preparation"));
        for (Long id : List.of(sameDayEarlier, oldest)) {
            assertThat(hrefsToDetail(filtered, id)).containsExactly(LIST + "/" + id + "?state=preparation");
        }
        String all = html(list(""));
        for (Long id : List.of(sameDayLater, sameDayEarlier, old, oldest)) {
            assertThat(hrefsToDetail(all, id)).containsExactly(LIST + "/" + id);
        }
    }

    @Test
    void backLinkKeepsAValidFilterAndDropsMissingOrInvalidOnes() throws Exception {
        assertThat(backLinkTag(detail(old, "?state=preparation"))).contains("href=\"" + LIST + "?state=preparation\"");
        assertThat(backLinkTag(detail(old, ""))).contains("href=\"" + LIST + "\"");
        String invalid = detail(old, "?state=inventado");
        assertThat(backLinkTag(invalid)).contains("href=\"" + LIST + "\"");
        assertThat(invalid).doesNotContain(INVALID_NOTICE).doesNotContain("inventado");
    }

    @Test
    void bothDetailFormsCarryTheHiddenFilterOnlyWithAValidOne() throws Exception {
        List<String> forms = formsOf(detail(old, "?state=preparation"));
        assertThat(forms).hasSize(2);
        assertThat(forms.get(0)).contains("/state").contains(HIDDEN_PREPARATION);
        assertThat(forms.get(1)).contains("/notify").contains(HIDDEN_PREPARATION);

        for (String query : List.of("", "?state=inventado")) {
            assertThat(detail(old, query)).as(query).doesNotContain("type=\"hidden\" name=\"state\"");
        }
    }

    @Test
    void scriptPassedAsFilterIsNeverReflectedInTheDetail() throws Exception {
        assertThat(detail(old, "?state=%3Cscript%3Ealert(1)%3C%2Fscript%3E"))
                .doesNotContain("<script>alert").doesNotContain("alert(1)");
    }

    @Test
    void clientGets403AndGuestGoesToLoginOnAFilteredList() throws Exception {
        assertThat(mockMvc.perform(get(LIST + "?state=preparation").with(TestAuth.client()))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
        var guest = mockMvc.perform(get(LIST + "?state=preparation")).andReturn().getResponse();
        assertThat(guest.getStatus()).isEqualTo(302);
        assertThat(guest.getRedirectedUrl()).contains("/pasteleria/login");
    }
}
