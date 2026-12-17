package cn.edu.hdu.express.service;

import cn.edu.hdu.express.dto.response.InboundResponses.Refusal;

import java.time.OffsetDateTime;
import java.util.List;

/** REQ-003实现此接口。写入须加入调用方事务，锁定并复核包裹、原学生和申请状态。 冲突抛ApiException.conflict，禁止独立提交。历史查询须同时返回已撤回申请。 */
public interface StudentParcelPort {
    record History(List<Refusal> refusals, OffsetDateTime pickedUpAt) {}

    History history(String inboundId);

    void startReturn(String inboundId, String studentId, String requestNo, OffsetDateTime time);

    void finishReturn(String inboundId, String studentId, String requestNo, OffsetDateTime time);

    String endByCorrection(
            String inboundId,
            String oldStudentId,
            String correctionId,
            String operatorId,
            OffsetDateTime time);
}
