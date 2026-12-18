package com.aladdin.system.edu.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.edu.entity.EduMessage;
import com.aladdin.system.edu.service.EduContextService;
import com.aladdin.system.edu.service.EduMessageService;
import com.aladdin.system.grade.dao.GsUserDao;
import com.aladdin.system.grade.entity.GsUser;
import com.aladdin.system.train.dao.TrUserDao;
import com.aladdin.system.train.entity.TrUser;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 教学域-消息通知控制器(成绩/培训共用)
 * domain 由登录态id区间推导，平台系统用户需显式传 domain
 *
 * @author cles
 * @date 2026/12/15
 */
@RestController
@RequestMapping("/msg")
public class EduMessageController {

    private final EduMessageService messageService;
    private final EduContextService contextService;
    private final GsUserDao gsUserDao;
    private final TrUserDao trUserDao;

    public EduMessageController(EduMessageService messageService, EduContextService contextService,
                                GsUserDao gsUserDao, TrUserDao trUserDao) {
        this.messageService = messageService;
        this.contextService = contextService;
        this.gsUserDao = gsUserDao;
        this.trUserDao = trUserDao;
    }

    /** 我收到的消息 */
    @GetMapping("/my")
    public R<PageResult<EduMessage>> my(PageQuery pageQuery,
                                        @RequestParam(required = false) String msgType,
                                        @RequestParam(required = false) String domain) {
        EduContextService.Context ctx = contextService.resolve(domain);
        if (ctx.sysUser) {
            return R.ok(new PageResult<>(pageQuery.getPage(), pageQuery.getLimit(), 0L, List.of()));
        }
        return R.ok(messageService.myPage(ctx.domain, ctx.userId, ctx.role, ctx.classId, pageQuery, msgType));
    }

    /** 未读数量(前端红点) */
    @GetMapping("/unread-count")
    public R<Map<String, Object>> unreadCount(@RequestParam(required = false) String domain) {
        EduContextService.Context ctx = contextService.resolve(domain);
        Map<String, Object> data = new HashMap<>();
        data.put("count", ctx.sysUser ? 0L
                : messageService.unreadCount(ctx.domain, ctx.userId, ctx.role, ctx.classId));
        return R.ok(data);
    }

    /** 消息详情(自动标记已读) */
    @GetMapping("/{id}")
    public R<EduMessage> detail(@PathVariable Long id, @RequestParam(required = false) String domain) {
        EduContextService.Context ctx = contextService.resolve(domain);
        if (ctx.sysUser) {
            EduMessage message = messageService.visibleMessageForAdmin(id, ctx.domain);
            return R.ok(message);
        }
        EduMessage message = messageService.visibleMessage(id, ctx.domain, ctx.userId, ctx.role, ctx.classId);
        messageService.markRead(id, ctx.domain, ctx.userId);
        return R.ok(message);
    }

    @PostMapping("/read/{id}")
    public R<Void> read(@PathVariable Long id, @RequestParam(required = false) String domain) {
        EduContextService.Context ctx = contextService.resolve(domain);
        if (!ctx.sysUser) {
            messageService.visibleMessage(id, ctx.domain, ctx.userId, ctx.role, ctx.classId);
            messageService.markRead(id, ctx.domain, ctx.userId);
        }
        return R.ok();
    }

    @PostMapping("/read-all")
    public R<Void> readAll(@RequestParam(required = false) String domain) {
        EduContextService.Context ctx = contextService.resolve(domain);
        if (!ctx.sysUser) {
            messageService.markAllRead(ctx.domain, ctx.userId, ctx.role, ctx.classId);
        }
        return R.ok();
    }

    /** 发送通知/留言：单发(receiverId) 或 角色/班级广播，按角色限制发送对象 */
    @PostMapping("/send")
    public R<Void> send(@RequestBody EduMessage message, @RequestParam(required = false) String domain) {
        EduContextService.Context ctx = contextService.resolve(domain);
        message.setDomain(ctx.domain);
        message.setSenderId(ctx.sysUser ? 0L : ctx.userId);
        message.setSenderName(ctx.sysUser ? "系统管理员" : ctx.realName);
        String error = validateSend(ctx, message);
        if (error != null) {
            return R.fail(GlobalErrorCode.FORBIDDEN.getCode(), error);
        }
        messageService.send(message);
        return R.ok();
    }

    /** 删除自己发送的消息(管理员可删除任意消息) */
    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id, @RequestParam(required = false) String domain) {
        EduContextService.Context ctx = contextService.resolve(domain);
        messageService.remove(id, ctx.domain, ctx.userId, ctx.admin);
        return R.ok();
    }

    /** 可发送对象(按角色)，用于前端选择具体收件人 */
    @GetMapping("/contacts")
    public R<List<Map<String, Object>>> contacts(@RequestParam(required = false) String role,
                                                 @RequestParam(required = false) String domain) {
        EduContextService.Context ctx = contextService.resolve(domain);
        String queryRole = role;
        if ("student".equals(ctx.role) && !ctx.admin) {
            queryRole = "teacher";
        }
        List<Map<String, Object>> result = new ArrayList<>();
        if ("gs".equals(ctx.domain)) {
            QueryWrapper wrapper = QueryWrapper.create().where(new QueryColumn("status").eq(1));
            if (queryRole != null && !queryRole.isEmpty()) {
                wrapper.and(new QueryColumn("role").eq(queryRole));
            }
            if (!ctx.admin && "teacher".equals(ctx.role)) {
                wrapper.and(new QueryColumn("role").in("student", "teacher"));
            }
            for (GsUser user : gsUserDao.selectListByQuery(wrapper)) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", user.getId());
                row.put("realName", user.getRealName());
                row.put("role", user.getRole());
                row.put("classId", user.getClassId());
                result.add(row);
            }
        } else {
            QueryWrapper wrapper = QueryWrapper.create().where(new QueryColumn("status").eq(1));
            if (queryRole != null && !queryRole.isEmpty()) {
                wrapper.and(new QueryColumn("role").eq(queryRole));
            }
            if (!ctx.admin && "teacher".equals(ctx.role)) {
                wrapper.and(new QueryColumn("role").in("student", "teacher"));
            }
            for (TrUser user : trUserDao.selectListByQuery(wrapper)) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", user.getId());
                row.put("realName", user.getRealName());
                row.put("role", user.getRole());
                result.add(row);
            }
        }
        return R.ok(result);
    }

    /** 管理端：域内消息台账 */
    @GetMapping("/page")
    public R<PageResult<EduMessage>> page(PageQuery pageQuery,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String msgType,
                                          @RequestParam(required = false) String domain) {
        EduContextService.Context ctx = contextService.resolve(domain);
        if (!ctx.admin) {
            return R.fail(GlobalErrorCode.FORBIDDEN.getCode(), "仅管理员可查看消息台账");
        }
        return R.ok(messageService.domainPage(ctx.domain, pageQuery, keyword, msgType));
    }

    private String validateSend(EduContextService.Context ctx, EduMessage message) {
        if (ctx.admin) {
            return null;
        }
        String targetRole = message.getReceiverRole() == null ? "" : message.getReceiverRole();
        Long receiverId = message.getReceiverId();
        boolean direct = receiverId != null && receiverId > 0;
        if ("student".equals(ctx.role)) {
            if (targetRole.isEmpty() && !direct) {
                return "请选择接收老师";
            }
            if (!targetRole.isEmpty() && !"teacher".equals(targetRole)) {
                return "学生仅可向老师发送留言";
            }
            if (direct) {
                String target = roleOf(ctx.domain, receiverId);
                if (!"teacher".equals(target)) {
                    return "学生仅可向老师发送留言";
                }
            }
            message.setClassId(null);
            return null;
        }
        if ("teacher".equals(ctx.role) || "finance".equals(ctx.role)) {
            if (targetRole.isEmpty() && !direct) {
                return "请选择接收角色";
            }
            if ("admin".equals(targetRole)) {
                return "无权向管理员群发消息";
            }
            if (direct) {
                String target = roleOf(ctx.domain, receiverId);
                if ("admin".equals(target)) {
                    return "无权向管理员发送消息";
                }
            }
        }
        return null;
    }

    private String roleOf(String domain, Long userId) {
        if (userId == null) {
            return "";
        }
        if ("gs".equals(domain)) {
            GsUser user = gsUserDao.selectOneById(userId);
            return user == null ? "" : user.getRole();
        }
        TrUser user = trUserDao.selectOneById(userId);
        return user == null ? "" : user.getRole();
    }
}
