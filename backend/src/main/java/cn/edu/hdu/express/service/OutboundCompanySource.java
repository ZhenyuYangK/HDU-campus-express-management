package cn.edu.hdu.express.service;

import cn.edu.hdu.express.common.validation.Inputs;
import cn.edu.hdu.express.repository.ShipmentRepository;

import org.springframework.stereotype.Component;

/** LOG-004-07: REQ-004侧快递公司引用检查，加入REQ-001当前事务，读取异常不吞掉。 */
@Component
public class OutboundCompanySource implements CompanyReferenceSource {
    private final ShipmentRepository shipments;

    public OutboundCompanySource(ShipmentRepository shipments) {
        this.shipments = shipments;
    }

    @Override
    public Side side() {
        return Side.OUTBOUND;
    }

    @Override
    public boolean hasReference(String companyId) {
        return shipments.referencesCompany(Inputs.id(companyId, "companyId"));
    }
}
