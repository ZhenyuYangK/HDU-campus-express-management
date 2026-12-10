package cn.edu.hdu.express.service;

import cn.edu.hdu.express.common.exception.ApiException;
import cn.edu.hdu.express.common.validation.Inputs;
import cn.edu.hdu.express.dto.response.ReferenceResponses.Company;
import cn.edu.hdu.express.entity.Role;
import cn.edu.hdu.express.repository.ReferenceRepository;
import cn.edu.hdu.express.service.CompanyReferenceSource.Side;
import cn.edu.hdu.express.service.SessionAccess.Principal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
public class ReferenceService {
    private static final Logger LOG = LoggerFactory.getLogger(ReferenceService.class);
    private final ReferenceRepository references;
    private final SessionAccess sessions;
    private final Map<Side, CompanyReferenceSource> sources = new EnumMap<>(Side.class);

    public ReferenceService(ReferenceRepository references, SessionAccess sessions, List<CompanyReferenceSource> sources) {
        this.references = references;
        this.sessions = sessions;
        for (var source : sources) {
            if (this.sources.putIfAbsent(source.side(), source) != null) {
                throw new IllegalStateException("一个业务侧只能登记一个公司引用来源");
            }
        }
    }

    public List<Company> companies() {
        return references.companies();
    }

    public List<String> locations() {
        return references.locations();
    }

    @Transactional
    public Company create(Principal actor, String name) {
        sessions.require(actor, true, false, Role.admin);
        var saved = Inputs.name(name, "companyName");
        try {
            return references.create(saved);
        } catch (DuplicateKeyException error) {
            throw duplicateCompany();
        }
    }

    @Transactional
    public Company rename(Principal actor, String id, String name) {
        sessions.require(actor, true, false, Role.admin);
        requireCompany(id, true);
        var saved = Inputs.name(name, "companyName");
        try {
            references.rename(id, saved);
        } catch (DuplicateKeyException error) {
            throw duplicateCompany();
        }
        return new Company(id, saved);
    }

    @Transactional(readOnly = true)
    public void checkDeletion(String id) {
        requireCompany(id, false);
        checkReferences(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(Principal actor, String id) {
        sessions.require(actor, true, false, Role.admin);
        requireCompany(id, true);
        checkReferences(id);
        try {
            if (references.delete(id) != 1) throw ApiException.missing("快递公司不存在");
        } catch (DataIntegrityViolationException error) {
            if (error.getMostSpecificCause() instanceof SQLException sql && sql.getErrorCode() == 1451) {
                throw ApiException.conflict("该公司已有业务引用，已保留公司");
            }
            throw error;
        }
    }

    private void requireCompany(String id, boolean lock) {
        references.company(id, lock).orElseThrow(() -> ApiException.missing("快递公司不存在"));
    }

    private void checkReferences(String id) {
        var used = new ArrayList<String>();
        var unavailable = new ArrayList<String>();
        for (var side : Side.values()) {
            String label = side == Side.INBOUND ? "收件" : "寄件";
            var source = sources.get(side);
            try {
                if (source == null) {
                    unavailable.add(label);
                } else if (source.hasReference(id)) {
                    used.add(label);
                }
            } catch (RuntimeException error) {
                LOG.warn("公司引用核实失败 side={} exception={}", side, error.getClass().getSimpleName());
                unavailable.add(label);
            }
        }
        if (!used.isEmpty()) {
            throw ApiException.conflict("该公司已有" + String.join("和", used) + "业务引用，已保留公司");
        }
        if (!unavailable.isEmpty()) {
            throw ApiException.unavailable("暂无法核实" + String.join("和", unavailable) + "引用，已保留公司，请稍后重试");
        }
    }

    private static ApiException duplicateCompany() {
        return ApiException.conflict("companyName", "快递公司名称已存在");
    }
}
