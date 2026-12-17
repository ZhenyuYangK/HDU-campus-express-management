package cn.edu.hdu.express.service;

import cn.edu.hdu.express.common.exception.ApiException;
import cn.edu.hdu.express.repository.InboundRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** REQ-003在自己的取件、拒收或撤回事务中调用。学生ID必须来自已验证的Session。 调用方负责核验凭证、保存事件和申请，失败必须向外抛异常，使包裹变更一并回滚。 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ParcelOperations {
    private final InboundRepository records;

    public ParcelOperations(InboundRepository records) {
        this.records = records;
    }

    public enum Action {
        PICK_UP,
        REFUSE,
        WITHDRAW
    }

    public record LockedParcel(
            String inboundId,
            String inboundNo,
            String status,
            long version,
            String pickupCode,
            String phoneSuffix) {
        @Override
        public String toString() {
            return "LockedParcel[" + inboundNo + "]";
        }
    }

    @Transactional(readOnly = true)
    public java.util.List<InboundRepository.Owned> owned(String studentId, int page, int size) {
        if (studentId == null || studentId.isBlank()) throw ApiException.forbidden("缺少学生身份");
        if (page < 1 || size < 1 || size > 100) throw ApiException.invalid("page", "请检查分页参数");
        return records.owned(studentId, size, (long) (page - 1) * size);
    }

    public LockedParcel lockOwned(String inboundNo, String studentId) {
        var p = records.find(inboundNo, true);
        if (studentId == null || !studentId.equals(p.account()))
            throw ApiException.forbidden("包裹不属于当前学生");
        return new LockedParcel(
                p.id(),
                inboundNo,
                p.row().packageStatus(),
                p.row().version(),
                p.pickup(),
                p.row().receiverPhone().substring(7));
    }

    public void apply(String inboundNo, String studentId, long expectedVersion, Action action) {
        var p = records.find(inboundNo, true);
        if (studentId == null || !studentId.equals(p.account()))
            throw ApiException.forbidden("包裹不属于当前学生");
        String from = action == Action.WITHDRAW ? "REFUSED_PENDING_RETURN" : "PENDING_PICKUP";
        if (p.row().version() != expectedVersion || !from.equals(p.row().packageStatus()))
            throw ApiException.conflict("包裹状态已变化，请刷新");
        records.advance(
                p,
                switch (action) {
                    case PICK_UP -> "PICKED_UP";
                    case REFUSE -> "REFUSED_PENDING_RETURN";
                    case WITHDRAW -> "PENDING_PICKUP";
                });
    }
}
