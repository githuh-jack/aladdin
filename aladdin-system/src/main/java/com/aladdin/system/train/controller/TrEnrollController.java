package com.aladdin.system.train.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.edu.service.EduAuditService;
import com.aladdin.system.edu.service.EduMessageService;
import com.aladdin.system.train.dao.TrClassDao;
import com.aladdin.system.train.dao.TrCourseDao;
import com.aladdin.system.train.dao.TrEnrollDao;
import com.aladdin.system.train.dao.TrLessonLogDao;
import com.aladdin.system.train.dao.TrOrderDao;
import com.aladdin.system.train.dao.TrPackageDao;
import com.aladdin.system.train.dao.TrUserDao;
import com.aladdin.system.train.entity.TrClass;
import com.aladdin.system.train.entity.TrCourse;
import com.aladdin.system.train.entity.TrEnroll;
import com.aladdin.system.train.entity.TrLessonLog;
import com.aladdin.system.train.entity.TrOrder;
import com.aladdin.system.train.entity.TrPackage;
import com.aladdin.system.train.entity.TrUser;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import static com.aladdin.system.train.entity.table.TrEnrollTableDef.TR_ENROLL;
import static com.aladdin.system.train.entity.table.TrOrderTableDef.TR_ORDER;

/**
 * 培训系统-报名收费(报名发课时 / 缴费 / 退费)
 *
 * @author cles
 * @date 2026/12/15
 */
@RestController
@RequestMapping("/tr")
public class TrEnrollController {

    private static final DateTimeFormatter ORDER_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final TrEnrollDao trEnrollDao;
    private final TrOrderDao trOrderDao;
    private final TrClassDao trClassDao;
    private final TrCourseDao trCourseDao;
    private final TrUserDao trUserDao;
    private final TrLessonLogDao trLessonLogDao;
    private final TrPackageDao trPackageDao;
    private final EduMessageService messageService;
    private final EduAuditService auditService;
    private final TrAuthHelper auth;

    public TrEnrollController(TrEnrollDao trEnrollDao, TrOrderDao trOrderDao, TrClassDao trClassDao,
                              TrCourseDao trCourseDao, TrUserDao trUserDao, TrLessonLogDao trLessonLogDao,
                              TrPackageDao trPackageDao, EduMessageService messageService,
                              EduAuditService auditService, TrAuthHelper auth) {
        this.trEnrollDao = trEnrollDao;
        this.trOrderDao = trOrderDao;
        this.trClassDao = trClassDao;
        this.trCourseDao = trCourseDao;
        this.trUserDao = trUserDao;
        this.trLessonLogDao = trLessonLogDao;
        this.trPackageDao = trPackageDao;
        this.messageService = messageService;
        this.auditService = auditService;
        this.auth = auth;
    }

    // ==================== 报名 ====================

    @GetMapping("/enroll/page")
    public R<PageResult<TrEnroll>> enrollPage(PageQuery pageQuery,
                                             @RequestParam(required = false) Long classId,
                                             @RequestParam(required = false) Long studentId,
                                             @RequestParam(required = false) Integer status) {
        auth.requireRole("teacher", "finance");
        QueryWrapper wrapper = QueryWrapper.create();
        if (classId != null) {
            auth.requireClassAccess(classId);
            wrapper.and(TR_ENROLL.CLASS_ID.eq(classId));
        } else {
            List<Long> scope = auth.accessibleClassIds();
            if (scope != null) {
                if (scope.isEmpty()) {
                    return R.ok(new PageResult<>(pageQuery.getPage(), pageQuery.getLimit(), 0L, List.of()));
                }
                wrapper.and(TR_ENROLL.CLASS_ID.in(scope));
            }
        }
        if (studentId != null) {
            wrapper.and(TR_ENROLL.STUDENT_ID.eq(studentId));
        }
        if (status != null) {
            wrapper.and(TR_ENROLL.STATUS.eq(status));
        }
        wrapper.orderBy(TR_ENROLL.ID, false);
        Page<TrEnroll> page = trEnrollDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        fillEnrolls(page.getRecords());
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    /**
     * 报名：校验容量 → 生成订单 → 建课时账户 → 记发放流水
     */
    @PostMapping("/enroll/save")
    @Transactional(rollbackFor = Exception.class)
    public R<Map<String, Object>> enroll(@RequestBody Map<String, Object> body) {
        auth.requireRole("finance", "teacher");
        Long classId = toLong(body.get("classId"));
        Long studentId = toLong(body.get("studentId"));
        if (classId == null || studentId == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择班级与学员");
        }
        TrClass clazz = trClassDao.selectOneById(classId);
        if (clazz == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "班级不存在");
        }
        auth.requireClassAccess(classId);
        if (clazz.getStatus() == null || clazz.getStatus() != 1) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该班级已停班");
        }
        TrUser student = trUserDao.selectOneById(studentId);
        if (student == null || !"student".equals(student.getRole())) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "学员账号无效");
        }
        TrEnroll existing = trEnrollDao.selectOneByQuery(QueryWrapper.create()
                .where(TR_ENROLL.CLASS_ID.eq(classId)).and(TR_ENROLL.STUDENT_ID.eq(studentId)));
        if (existing == null) {
            Long enrolled = trEnrollDao.selectCountByQuery(QueryWrapper.create()
                    .where(TR_ENROLL.CLASS_ID.eq(classId)).and(TR_ENROLL.STATUS.in(0, 1)));
            if (clazz.getCapacity() != null && clazz.getCapacity() > 0
                    && enrolled != null && enrolled >= clazz.getCapacity()) {
                return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "班级已满员");
            }
        }
        TrCourse course = trCourseDao.selectOneById(clazz.getCourseId());
        int lessons = body.get("totalLessons") == null ? (course == null || course.getTotalLessons() == null ? 0 : course.getTotalLessons())
                : Integer.parseInt(String.valueOf(body.get("totalLessons")));
        if (lessons <= 0) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "课时数必须大于0");
        }
        BigDecimal amount = body.get("amount") == null
                ? (course == null || course.getPrice() == null ? BigDecimal.ZERO : course.getPrice())
                : new BigDecimal(String.valueOf(body.get("amount")));
        boolean renewed = existing != null;
        Map<String, Object> data = purchase(clazz, studentId, existing, lessons, amount,
                body.get("remark") == null ? "" : String.valueOf(body.get("remark")), renewed ? 2 : 1);
        return R.ok(renewed ? "续费成功，待缴费" : "报名成功，待缴费", data);
    }

    /**
     * 续费：同一班级追加课包并累加课时，不新增报名账户
     */
    @PostMapping("/enroll/renew")
    @Transactional(rollbackFor = Exception.class)
    public R<Map<String, Object>> renew(@RequestBody Map<String, Object> body) {
        auth.requireRole("finance", "teacher");
        Long enrollId = toLong(body.get("enrollId"));
        if (enrollId == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择报名记录");
        }
        TrEnroll enroll = trEnrollDao.selectOneById(enrollId);
        if (enroll == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "报名记录不存在");
        }
        TrClass clazz = trClassDao.selectOneById(enroll.getClassId());
        if (clazz == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "班级不存在");
        }
        auth.requireClassAccess(clazz.getId());
        Long courseId = enroll.getCourseId() == null ? clazz.getCourseId() : enroll.getCourseId();
        TrCourse course = trCourseDao.selectOneById(courseId);
        int lessons = body.get("totalLessons") == null
                ? (course == null || course.getTotalLessons() == null ? 0 : course.getTotalLessons())
                : Integer.parseInt(String.valueOf(body.get("totalLessons")));
        if (lessons <= 0) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "续费课时必须大于0");
        }
        BigDecimal amount = body.get("amount") == null
                ? (course == null || course.getPrice() == null ? BigDecimal.ZERO : course.getPrice())
                : new BigDecimal(String.valueOf(body.get("amount")));
        Map<String, Object> data = purchase(clazz, enroll.getStudentId(), enroll, lessons, amount,
                body.get("remark") == null ? "" : String.valueOf(body.get("remark")), 2);
        return R.ok("续费成功，待缴费", data);
    }

    /**
     * 购买课时：生成订单 + 课包 + 累加课时 + 发放流水（首报与续费共用）
     */
    private Map<String, Object> purchase(TrClass clazz, Long studentId, TrEnroll enroll,
                                         int lessons, BigDecimal amount, String remark, int source) {
        TrOrder order = new TrOrder();
        order.setOrderNo("TRO" + LocalDateTime.now().format(ORDER_TIME)
                + ThreadLocalRandom.current().nextInt(100, 999));
        order.setStudentId(studentId);
        order.setClassId(clazz.getId());
        order.setCourseId(clazz.getCourseId());
        order.setAmount(amount);
        order.setPayStatus(0);
        order.setPayType("");
        order.setRefundAmount(BigDecimal.ZERO);
        order.setRemark(remark);
        order.setSys001(LocalDateTime.now());
        order.setSys005(1);
        trOrderDao.insert(order);

        boolean isNew = enroll == null;
        if (isNew) {
            enroll = new TrEnroll();
            enroll.setClassId(clazz.getId());
            enroll.setStudentId(studentId);
            enroll.setCourseId(clazz.getCourseId());
            enroll.setOrderId(order.getId());
            // 未缴费前不发放课时，课时账户为待缴费状态
            enroll.setTotalLessons(0);
            enroll.setUsedLessons(0);
            enroll.setStatus(0);
            enroll.setSys001(LocalDateTime.now());
            enroll.setSys005(1);
            trEnrollDao.insert(enroll);
        } else {
            enroll.setOrderId(order.getId());
        }

        TrPackage pkg = new TrPackage();
        pkg.setEnrollId(enroll.getId());
        pkg.setStudentId(studentId);
        pkg.setClassId(clazz.getId());
        pkg.setOrderId(order.getId());
        pkg.setLessons(lessons);
        pkg.setRefundedLessons(0);
        pkg.setAmount(amount);
        pkg.setSource(source);
        pkg.setRemark(remark);
        pkg.setSys001(LocalDateTime.now());
        pkg.setSys005(1);
        trPackageDao.insert(pkg);

        auditService.record("tr", auth.currentUserId(), currentName(), "报名待缴费", "order", order.getId(),
                order.getOrderNo() + " 课时:" + lessons + " 金额:" + amount);

        Map<String, Object> data = new java.util.HashMap<>();
        data.put("enrollId", enroll.getId());
        data.put("orderId", order.getId());
        data.put("orderNo", order.getOrderNo());
        data.put("amount", order.getAmount());
        data.put("packageId", pkg.getId());
        data.put("totalLessons", enroll.getTotalLessons());
        data.put("pendingLessons", lessons);
        data.put("payStatus", 0);
        data.put("renewed", !isNew);
        return data;
    }

    @PostMapping("/enroll/pause/{id}")
    public R<Void> pause(@PathVariable Long id) {
        auth.requireRole("teacher", "finance");
        TrEnroll enroll = trEnrollDao.selectOneById(id);
        if (enroll == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        auth.requireClassAccess(enroll.getClassId());
        if (enroll.getStatus() != null && enroll.getStatus() == 0) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该报名尚未缴费，不能停课");
        }
        enroll.setStatus(2);
        return trEnrollDao.update(enroll) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/enroll/resume/{id}")
    public R<Void> resume(@PathVariable Long id) {
        auth.requireRole("teacher", "finance");
        TrEnroll enroll = trEnrollDao.selectOneById(id);
        if (enroll == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        auth.requireClassAccess(enroll.getClassId());
        if (enroll.getStatus() != null && enroll.getStatus() == 0) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该报名尚未缴费，请先确认收款");
        }
        enroll.setStatus(1);
        return trEnrollDao.update(enroll) > 0 ? R.ok() : R.fail();
    }

    // ==================== 订单/收费 ====================

    @GetMapping("/order/page")
    public R<PageResult<TrOrder>> orderPage(PageQuery pageQuery,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) Integer payStatus,
                                            @RequestParam(required = false) Long studentId) {
        auth.requireRole("finance");
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.and(TR_ORDER.ORDER_NO.like(keyword));
        }
        if (payStatus != null) {
            wrapper.and(TR_ORDER.PAY_STATUS.eq(payStatus));
        }
        if (studentId != null) {
            wrapper.and(TR_ORDER.STUDENT_ID.eq(studentId));
        }
        wrapper.orderBy(TR_ORDER.ID, false);
        Page<TrOrder> page = trOrderDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        fillOrders(page.getRecords());
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @PostMapping("/order/pay/{id}")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> pay(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        auth.requireRole("finance");
        TrOrder order = trOrderDao.selectOneById(id);
        if (order == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        if (order.getPayStatus() != null && order.getPayStatus() == 1) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该订单已支付");
        }
        if (order.getPayStatus() != null && order.getPayStatus() == 2) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该订单已退款，不能再次支付");
        }
        order.setPayStatus(1);
        order.setPayType(body == null || body.get("payType") == null ? "cash" : body.get("payType"));
        order.setPayTime(LocalDateTime.now());
        trOrderDao.update(order);

        // 支付成功后才发放课时：以课包为凭证，request_no 幂等防重复发放
        TrPackage pkg = trPackageDao.selectOneByQuery(QueryWrapper.create()
                .where(new com.mybatisflex.core.query.QueryColumn("order_id").eq(id)));
        int granted = 0;
        if (pkg != null) {
            String requestNo = "PK" + pkg.getId();
            Long duplicated = trLessonLogDao.selectCountByQuery(QueryWrapper.create()
                    .where(new com.mybatisflex.core.query.QueryColumn("request_no").eq(requestNo)));
            TrEnroll enroll = trEnrollDao.selectOneById(pkg.getEnrollId());
            if (enroll != null && (duplicated == null || duplicated == 0)) {
                int total = safe(enroll.getTotalLessons());
                int lessons = safe(pkg.getLessons());
                int newTotal = total + lessons;
                TrEnroll update = new TrEnroll();
                update.setId(enroll.getId());
                update.setTotalLessons(newTotal);
                if (enroll.getStatus() == null || enroll.getStatus() == 0 || enroll.getStatus() == 3) {
                    update.setStatus(1);
                }
                trEnrollDao.update(update);

                TrLessonLog log = new TrLessonLog();
                log.setEnrollId(enroll.getId());
                log.setStudentId(enroll.getStudentId());
                log.setClassId(enroll.getClassId());
                log.setChangeType(1);
                log.setDelta(lessons);
                log.setBalanceAfter(newTotal - safe(enroll.getUsedLessons()));
                log.setRequestNo(requestNo);
                log.setOperatorId(auth.currentUserId());
                log.setRemark(pkg.getSource() != null && pkg.getSource() == 2 ? "续费缴费发放课时" : "报名缴费发放课时");
                log.setSys001(LocalDateTime.now());
                log.setSys005(1);
                trLessonLogDao.insert(log);
                granted = lessons;
            }
            if (pkg.getExpireDate() == null) {
                TrCourse course = trCourseDao.selectOneById(order.getCourseId());
                int validDays = course == null || course.getValidDays() == null ? 365 : course.getValidDays();
                pkg.setExpireDate(java.time.LocalDate.now().plusDays(validDays));
                trPackageDao.update(pkg);
            }
        } else {
            TrEnroll enroll = trEnrollDao.selectOneByQuery(QueryWrapper.create().where(TR_ENROLL.ORDER_ID.eq(id)));
            if (enroll != null && enroll.getStatus() != null && enroll.getStatus() == 0
                    && safe(enroll.getTotalLessons()) > 0) {
                TrEnroll update = new TrEnroll();
                update.setId(enroll.getId());
                update.setStatus(1);
                trEnrollDao.update(update);
            }
        }

        String senderName = currentName();
        messageService.push("tr", auth.currentUserId(), senderName, "notice",
                "缴费成功通知", "订单 " + order.getOrderNo() + " 已缴费成功，金额 " + order.getAmount() + " 元"
                        + (granted > 0 ? "，已发放 " + granted + " 课时。" : "。"),
                "order", order.getId(), order.getStudentId(), null, null);
        auditService.record("tr", auth.currentUserId(), senderName, "确认收款", "order", order.getId(),
                order.getOrderNo() + " 金额:" + order.getAmount() + " 发放课时:" + granted);
        return R.ok();
    }

    /**
     * 退费：按剩余课时折算金额，扣减课时余额并记冲正流水
     */
    @PostMapping("/order/refund")
    @Transactional(rollbackFor = Exception.class)
    public R<Map<String, Object>> refund(@RequestBody Map<String, Object> body) {
        auth.requireRole("finance");
        Long orderId = toLong(body.get("orderId"));
        if (orderId == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择订单");
        }
        TrOrder order = trOrderDao.selectOneById(orderId);
        if (order == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        if (order.getPayStatus() == null || order.getPayStatus() != 1) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "仅已支付订单可退费");
        }
        TrPackage pkg = trPackageDao.selectOneByQuery(QueryWrapper.create()
                .where(new com.mybatisflex.core.query.QueryColumn("order_id").eq(orderId)));
        TrEnroll enroll = pkg == null
                ? trEnrollDao.selectOneByQuery(QueryWrapper.create().where(TR_ENROLL.ORDER_ID.eq(orderId)))
                : trEnrollDao.selectOneById(pkg.getEnrollId());
        if (enroll == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "未找到对应课时账户");
        }
        int remain = safe(enroll.getTotalLessons()) - safe(enroll.getUsedLessons());
        int pkgRemain = pkg == null ? remain : Math.max(safe(pkg.getLessons()) - safe(pkg.getRefundedLessons()), 0);
        int refundable = Math.min(remain, pkgRemain);
        if (refundable <= 0) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该订单可退课时为0");
        }
        int refundLessons = body.get("lessons") == null ? refundable : Integer.parseInt(String.valueOf(body.get("lessons")));
        if (refundLessons <= 0 || refundLessons > refundable) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "退费课时需在1~" + refundable + "之间");
        }
        int totalLessons = safe(enroll.getTotalLessons());
        int priceLessons = pkg != null && safe(pkg.getLessons()) > 0 ? safe(pkg.getLessons()) : totalLessons;
        BigDecimal unitPrice = order.getAmount() == null || priceLessons == 0
                ? BigDecimal.ZERO
                : order.getAmount().divide(BigDecimal.valueOf(priceLessons), 2, RoundingMode.HALF_UP);
        BigDecimal refundAmount = unitPrice.multiply(BigDecimal.valueOf(refundLessons))
                .setScale(2, RoundingMode.HALF_UP);
        int newTotal = totalLessons - refundLessons;
        enroll.setTotalLessons(newTotal);
        enroll.setStatus(refundLessons == remain ? 3 : enroll.getStatus());
        trEnrollDao.update(enroll);
        if (pkg != null) {
            pkg.setRefundedLessons(safe(pkg.getRefundedLessons()) + refundLessons);
            trPackageDao.update(pkg);
        }

        TrLessonLog log = new TrLessonLog();
        log.setEnrollId(enroll.getId());
        log.setStudentId(enroll.getStudentId());
        log.setClassId(enroll.getClassId());
        log.setChangeType(3);
        log.setDelta(-refundLessons);
        log.setBalanceAfter(newTotal - safe(enroll.getUsedLessons()));
        String requestNo = body.get("requestNo") == null
                ? "RF" + orderId + "_" + System.currentTimeMillis()
                : String.valueOf(body.get("requestNo"));
        log.setRequestNo(requestNo);
        log.setOperatorId(auth.currentUserId());
        log.setRemark(body.get("remark") == null ? "退费扣减课时" : String.valueOf(body.get("remark")));
        log.setSys001(LocalDateTime.now());
        log.setSys005(1);
        trLessonLogDao.insert(log);

        BigDecimal refunded = order.getRefundAmount() == null ? BigDecimal.ZERO : order.getRefundAmount();
        order.setRefundAmount(refunded.add(refundAmount));
        boolean fullyRefunded = pkg != null
                ? safe(pkg.getRefundedLessons()) >= safe(pkg.getLessons())
                : refundLessons == remain;
        if (fullyRefunded) {
            order.setPayStatus(2);
        }
        trOrderDao.update(order);

        String senderName = auth.currentUser() == null ? "系统管理员" : auth.currentUser().getRealName();
        messageService.push("tr", auth.currentUserId(), senderName, "notice",
                "退费通知", "订单 " + order.getOrderNo() + " 已退费 " + refundAmount + " 元，退课时 " + refundLessons + " 节。",
                "refund", order.getId(), order.getStudentId(), null, null);

        Map<String, Object> data = new java.util.HashMap<>();
        data.put("refundAmount", refundAmount);
        data.put("refundLessons", refundLessons);
        data.put("remainLessons", newTotal - safe(enroll.getUsedLessons()));
        auditService.record("tr", auth.currentUserId(), currentName(), "订单退费", "order", orderId,
                "退课时:" + refundLessons + " 退金额:" + refundAmount);
        return R.ok("退费成功", data);
    }

    // ==================== 学员自助 ====================

    @GetMapping("/my/enrolls")
    public R<List<TrEnroll>> myEnrolls() {
        TrUser user = auth.currentUser();
        if (user == null || !"student".equals(user.getRole())) {
            return R.ok(List.of());
        }
        List<TrEnroll> list = trEnrollDao.selectListByQuery(QueryWrapper.create()
                .where(TR_ENROLL.STUDENT_ID.eq(user.getId()))
                .orderBy(TR_ENROLL.ID, false));
        fillEnrolls(list);
        return R.ok(list);
    }

    @GetMapping("/my/orders")
    public R<List<TrOrder>> myOrders() {
        TrUser user = auth.currentUser();
        if (user == null || !"student".equals(user.getRole())) {
            return R.ok(List.of());
        }
        List<TrOrder> list = trOrderDao.selectListByQuery(QueryWrapper.create()
                .where(TR_ORDER.STUDENT_ID.eq(user.getId()))
                .orderBy(TR_ORDER.ID, false));
        fillOrders(list);
        return R.ok(list);
    }

    private String currentName() {
        TrUser user = auth.currentUser();
        return user == null ? "系统管理员" : user.getRealName();
    }

    private void fillEnrolls(List<TrEnroll> enrolls) {
        if (enrolls == null || enrolls.isEmpty()) {
            return;
        }
        List<Long> studentIds = enrolls.stream().map(TrEnroll::getStudentId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> studentMap = studentIds.isEmpty() ? Map.of()
                : trUserDao.selectListByIds(studentIds).stream()
                .collect(Collectors.toMap(TrUser::getId, TrUser::getRealName, (a, b) -> a));
        List<Long> classIds = enrolls.stream().map(TrEnroll::getClassId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, TrClass> classMap = classIds.isEmpty() ? Map.of()
                : trClassDao.selectListByIds(classIds).stream()
                .collect(Collectors.toMap(TrClass::getId, c -> c, (a, b) -> a));
        List<Long> courseIds = classMap.values().stream().map(TrClass::getCourseId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> courseMap = courseIds.isEmpty() ? Map.of()
                : trCourseDao.selectListByIds(courseIds).stream()
                .collect(Collectors.toMap(TrCourse::getId, TrCourse::getName, (a, b) -> a));
        enrolls.forEach(e -> {
            e.setStudentName(studentMap.get(e.getStudentId()));
            TrClass clazz = classMap.get(e.getClassId());
            e.setClassName(clazz == null ? "" : clazz.getName());
            e.setCourseName(clazz == null ? "" : courseMap.getOrDefault(clazz.getCourseId(), ""));
            e.setRemainLessons(safe(e.getTotalLessons()) - safe(e.getUsedLessons()));
            if (e.getOrderId() != null) {
                TrOrder order = trOrderDao.selectOneById(e.getOrderId());
                e.setOrderNo(order == null ? "" : order.getOrderNo());
            }
        });
    }

    private void fillOrders(List<TrOrder> orders) {
        if (orders == null || orders.isEmpty()) {
            return;
        }
        List<Long> studentIds = orders.stream().map(TrOrder::getStudentId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> studentMap = studentIds.isEmpty() ? Map.of()
                : trUserDao.selectListByIds(studentIds).stream()
                .collect(Collectors.toMap(TrUser::getId, TrUser::getRealName, (a, b) -> a));
        List<Long> courseIds = orders.stream().map(TrOrder::getCourseId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> courseMap = courseIds.isEmpty() ? Map.of()
                : trCourseDao.selectListByIds(courseIds).stream()
                .collect(Collectors.toMap(TrCourse::getId, TrCourse::getName, (a, b) -> a));
        List<Long> classIds = orders.stream().map(TrOrder::getClassId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> classMap = classIds.isEmpty() ? Map.of()
                : trClassDao.selectListByIds(classIds).stream()
                .collect(Collectors.toMap(TrClass::getId, TrClass::getName, (a, b) -> a));
        orders.forEach(o -> {
            o.setStudentName(studentMap.get(o.getStudentId()));
            o.setCourseName(courseMap.get(o.getCourseId()));
            o.setClassName(classMap.get(o.getClassId()));
        });
    }

    private int safe(Integer value) {
        return value == null ? 0 : value;
    }

    private Long toLong(Object value) {
        if (value == null || String.valueOf(value).isEmpty()) {
            return null;
        }
        return Long.valueOf(String.valueOf(value));
    }
}
