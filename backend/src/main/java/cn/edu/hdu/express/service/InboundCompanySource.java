package cn.edu.hdu.express.service;

import cn.edu.hdu.express.repository.InboundRepository;

import org.springframework.stereotype.Component;

@Component
public class InboundCompanySource implements CompanyReferenceSource {
    private final InboundRepository records;

    public InboundCompanySource(InboundRepository records) {
        this.records = records;
    }

    @Override
    public Side side() {
        return Side.INBOUND;
    }

    @Override
    public boolean hasReference(String companyId) {
        return records.references(companyId);
    }
}
