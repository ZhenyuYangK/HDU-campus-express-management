package cn.edu.hdu.express.service;

/**
 * 收件与寄件模块分别实现。使用当前事务读取所有有效物理引用，包含已经办结的历史记录。
 * 引用列必须有指向courier_company的限制删除外键。读取失败应抛异常。
 */
public interface CompanyReferenceSource {
    enum Side { INBOUND, OUTBOUND }

    Side side();

    boolean hasReference(String companyId);
}
