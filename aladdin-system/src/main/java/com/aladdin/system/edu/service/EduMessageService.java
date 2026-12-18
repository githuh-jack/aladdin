package com.aladdin.system.edu.service;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.edu.dao.EduMessageDao;
import com.aladdin.system.edu.dao.EduMessageReadDao;
import com.aladdin.system.edu.entity.EduMessage;
import com.aladdin.system.edu.entity.EduMessageRead;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryCondition;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 教学域-消息通知服务(成绩/培训共用，按 domain 隔离)
 *
 * @author cles
 * @date 2026/12/15
 */
@Service
public class EduMessageService {

    private final EduMessageDao messageDao;
    private final EduMessageReadDao readDao;

    public EduMessageService(EduMessageDao messageDao, EduMessageReadDao readDao) {
        this.messageDao = messageDao;
        this.readDao = readDao;
    }

    /** 发送消息(单发/角色广播/班级广播/全体广播) */
    public void send(EduMessage message) {
        if (message.getDomain() == null || message.getDomain().isEmpty()) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "消息归属域不能为空");
        }
        if (message.getTitle() == null || message.getTitle().trim().isEmpty()) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "消息标题不能为空");
        }
        message.setId(null);
        if (message.getReceiverId() == null) {
            message.setReceiverId(0L);
        }
        if (message.getReceiverRole() == null) {
            message.setReceiverRole("");
        }
        if (message.getMsgType() == null || message.getMsgType().isEmpty()) {
            message.setMsgType("notice");
        }
        if (message.getStatus() == null) {
            message.setStatus(1);
        }
        message.setSys001(LocalDateTime.now());
        message.setSys005(1);
        messageDao.insert(message);
    }

    /** 业务侧便捷推送 */
    public void push(String domain, Long senderId, String senderName, String msgType,
                     String title, String content, String bizType, Long bizId,
                     Long receiverId, String receiverRole, Long classId) {
        EduMessage message = new EduMessage();
        message.setDomain(domain);
        message.setSenderId(senderId);
        message.setSenderName(senderName == null ? "" : senderName);
        message.setReceiverId(receiverId == null ? 0L : receiverId);
        message.setReceiverRole(receiverRole == null ? "" : receiverRole);
        message.setClassId(classId);
        message.setMsgType(msgType);
        message.setTitle(title);
        message.setContent(content == null ? "" : content);
        message.setBizType(bizType == null ? "" : bizType);
        message.setBizId(bizId);
        send(message);
    }

    /** 我可见的消息：点对点 + 角色/班级/全体广播 */
    public PageResult<EduMessage> myPage(String domain, Long userId, String role, Long classId,
                                         PageQuery pageQuery, String msgType) {
        QueryWrapper wrapper = QueryWrapper.create().where(visibleCondition(domain, userId, role, classId));
        if (msgType != null && !msgType.isEmpty()) {
            wrapper.and(new QueryColumn("msg_type").eq(msgType));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<EduMessage> page = messageDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        fillReadFlag(page.getRecords(), userId);
        return new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords());
    }

    /** 管理端查看域内全部消息 */
    public PageResult<EduMessage> domainPage(String domain, PageQuery pageQuery, String keyword, String msgType) {
        QueryWrapper wrapper = QueryWrapper.create().where(new QueryColumn("domain").eq(domain));
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.and(new QueryColumn("title").like(keyword).or(new QueryColumn("content").like(keyword)));
        }
        if (msgType != null && !msgType.isEmpty()) {
            wrapper.and(new QueryColumn("msg_type").eq(msgType));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<EduMessage> page = messageDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords());
    }

    public long unreadCount(String domain, Long userId, String role, Long classId) {
        List<EduMessage> visible = messageDao.selectListByQuery(QueryWrapper.create()
                .select(new QueryColumn("id"))
                .where(visibleCondition(domain, userId, role, classId)));
        if (visible.isEmpty()) {
            return 0;
        }
        List<Long> ids = visible.stream().map(EduMessage::getId).collect(Collectors.toList());
        Long read = readDao.selectCountByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId))
                .and(new QueryColumn("message_id").in(ids)));
        return Math.max(visible.size() - (read == null ? 0 : read), 0);
    }

    /** 标记已读(幂等) */
    public void markRead(Long messageId, String domain, Long userId) {
        if (messageId == null) {
            return;
        }
        Long exists = readDao.selectCountByQuery(QueryWrapper.create()
                .where(new QueryColumn("message_id").eq(messageId))
                .and(new QueryColumn("user_id").eq(userId)));
        if (exists != null && exists > 0) {
            return;
        }
        EduMessageRead read = new EduMessageRead();
        read.setMessageId(messageId);
        read.setDomain(domain);
        read.setUserId(userId);
        read.setReadTime(LocalDateTime.now());
        read.setSys001(LocalDateTime.now());
        read.setSys005(1);
        readDao.insert(read);
    }

    /** 全部标记已读 */
    public void markAllRead(String domain, Long userId, String role, Long classId) {
        List<EduMessage> list = messageDao.selectListByQuery(QueryWrapper.create()
                .select(new QueryColumn("id"))
                .where(visibleCondition(domain, userId, role, classId)));
        for (EduMessage message : list) {
            markRead(message.getId(), domain, userId);
        }
    }

    /** 单条消息可见性校验(必须命中本人或角色/班级广播) */
    public EduMessage visibleMessage(Long messageId, String domain, Long userId, String role, Long classId) {
        EduMessage message = messageDao.selectOneById(messageId);
        if (message == null || !domain.equals(message.getDomain())) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND);
        }
        boolean direct = message.getReceiverId() != null && message.getReceiverId() > 0
                && message.getReceiverId().equals(userId);
        String receiverRole = message.getReceiverRole() == null ? "" : message.getReceiverRole();
        boolean roleMatch = receiverRole.isEmpty() || receiverRole.equals(role == null ? "" : role);
        boolean classMatch = message.getClassId() == null || message.getClassId().equals(classId);
        boolean broadcast = (message.getReceiverId() == null || message.getReceiverId() == 0L)
                && roleMatch && classMatch;
        if (!direct && !broadcast) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "无权查看该消息");
        }
        return message;
    }

    /** 管理员查看域内任意消息 */
    public EduMessage visibleMessageForAdmin(Long messageId, String domain) {
        EduMessage message = messageDao.selectOneById(messageId);
        if (message == null || !domain.equals(message.getDomain())) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND);
        }
        return message;
    }

    /** 删除消息：仅发送人或管理员 */
    public void remove(Long messageId, String domain, Long userId, boolean admin) {
        EduMessage message = messageDao.selectOneById(messageId);
        if (message == null || !domain.equals(message.getDomain())) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND);
        }
        if (!admin && !Objects.equals(message.getSenderId(), userId)) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "只能删除自己发送的消息");
        }
        messageDao.deleteById(messageId);
    }

    private QueryCondition visibleCondition(String domain, Long userId, String role, Long classId) {
        String roleValue = role == null ? "" : role;
        QueryCondition roleCond = new QueryColumn("receiver_role").eq("").or(new QueryColumn("receiver_role").eq(roleValue));
        QueryCondition classCond = classId == null
                ? new QueryColumn("class_id").isNull()
                : new QueryColumn("class_id").isNull().or(new QueryColumn("class_id").eq(classId));
        QueryCondition broadcast = new QueryColumn("receiver_id").eq(0L).and(roleCond).and(classCond);
        return new QueryColumn("domain").eq(domain)
                .and(new QueryColumn("receiver_id").eq(userId).or(broadcast));
    }

    private void fillReadFlag(List<EduMessage> messages, Long userId) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        List<Long> ids = messages.stream().map(EduMessage::getId).collect(Collectors.toList());
        if (ids.isEmpty()) {
            return;
        }
        List<EduMessageRead> reads = readDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId))
                .and(new QueryColumn("message_id").in(ids)));
        Set<Long> readIds = reads == null ? Collections.emptySet()
                : reads.stream().map(EduMessageRead::getMessageId).collect(Collectors.toSet());
        messages.forEach(m -> m.setReadFlag(readIds.contains(m.getId())));
    }
}
