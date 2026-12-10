package cn.edu.hdu.express.service;

import cn.edu.hdu.express.common.exception.ApiException;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import java.util.LinkedHashMap;
import java.util.UUID;

@Component
public class CompanyDeletionConfirmations {
    private static final String CONFIRMATIONS = CompanyDeletionConfirmations.class.getName();
    private static final int MAX_CONFIRMATIONS = 64;
    private final ReferenceService references;

    public CompanyDeletionConfirmations(ReferenceService references) {
        this.references = references;
    }

    private static final class Confirmation {
        private final String companyId;
        private boolean deleted;

        private Confirmation(String companyId) {
            this.companyId = companyId;
        }
    }

    private static final class ConfirmationHistory extends LinkedHashMap<String, Confirmation> {}

    public String issue(HttpSession session, String companyId) {
        references.checkDeletion(companyId);
        synchronized (WebUtils.getSessionMutex(session)) {
            var history = (ConfirmationHistory) session.getAttribute(CONFIRMATIONS);
            if (history == null) {
                history = new ConfirmationHistory();
                session.setAttribute(CONFIRMATIONS, history);
            }
            if (history.size() >= MAX_CONFIRMATIONS) {
                history.remove(history.firstEntry().getKey());
            }
            String token = UUID.randomUUID().toString();
            history.put(token, new Confirmation(companyId));
            return token;
        }
    }

    public void delete(HttpSession session, SessionAccess.Principal actor, String companyId, String token) {
        Confirmation confirmation;
        synchronized (WebUtils.getSessionMutex(session)) {
            var history = (ConfirmationHistory) session.getAttribute(CONFIRMATIONS);
            confirmation = history == null ? null : history.get(token);
        }
        if (confirmation == null || !confirmation.companyId.equals(companyId)) {
            if (token == null || token.isBlank()) {
                throw ApiException.invalid("X-Delete-Confirmation", "请先核实引用并确认删除");
            }
            throw ApiException.conflict("删除确认已失效，请重新核实引用");
        }
        synchronized (confirmation) {
            if (!confirmation.deleted) {
                references.delete(actor, companyId);
                confirmation.deleted = true;
            }
        }
    }
}
