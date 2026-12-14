package com.pasteleriaPri.Pasteleria.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.support.SessionFlashMapManager;

import java.io.IOException;
import java.util.Map;

/**
 * Saves flash attributes and redirects from security components, which run outside
 * the DispatcherServlet and so cannot use RedirectAttributes.
 */
final class SecurityFlash {

    private SecurityFlash() {
    }

    static void redirect(HttpServletRequest request, HttpServletResponse response,
                         String url, Map<String, Object> attributes) throws IOException {
        FlashMap flashMap = new FlashMap();
        flashMap.putAll(attributes);
        new SessionFlashMapManager().saveOutputFlashMap(flashMap, request, response);
        response.sendRedirect(request.getContextPath() + url);
    }
}
