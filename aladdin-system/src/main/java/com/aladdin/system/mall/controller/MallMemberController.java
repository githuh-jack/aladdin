package com.aladdin.system.mall.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.mall.dao.MallMemberAddressDao;
import com.aladdin.system.mall.dao.MallMemberDao;
import com.aladdin.system.mall.dao.MallOrderDao;
import com.aladdin.system.mall.dao.MallPointsLogDao;
import com.aladdin.system.mall.entity.MallMember;
import com.aladdin.system.mall.entity.MallPointsLog;
import com.aladdin.system.support.SysUserHelper;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 积分兑换商城-会员积分账户
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/mall/member")
public class MallMemberController {

    private final MallMemberDao memberDao;
    private final MallPointsLogDao pointsLogDao;
    private final MallOrderDao orderDao;
    private final MallMemberAddressDao addressDao;
    private final SysUserHelper userHelper;

    public MallMemberController(MallMemberDao memberDao, MallPointsLogDao pointsLogDao,
                                MallOrderDao orderDao, MallMemberAddressDao addressDao,
                                SysUserHelper userHelper) {
        this.memberDao = memberDao;
        this.pointsLogDao = pointsLogDao;
        this.orderDao = orderDao;
        this.addressDao = addressDao;
        this.userHelper = userHelper;
    }

    @GetMapping("/page")
    public R<PageResult<MallMember>> page(PageQuery pageQuery,
                                         @RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("name").like(keyword)
                    .or(new QueryColumn("phone").like(keyword))
                    .or(new QueryColumn("member_no").like(keyword)));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<MallMember> page = memberDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/list")
    public R<List<MallMember>> list() {
        return R.ok(memberDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1))
                .orderBy(new QueryColumn("id"), false)));
    }

    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        MallMember member = memberDao.selectOneById(id);
        if (member == null) {
            return R.fail("会员不存在");
        }
        List<MallPointsLog> logs = pointsLogDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("member_id").eq(id))
                .orderBy(new QueryColumn("id"), false)
                .limit(20));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("record", member);
        data.put("logs", logs);
        return R.ok(data);
    }

    @PostMapping
    public R<Void> create(@RequestBody MallMember item) {
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("会员姓名不能为空");
        }
        item.setId(null);
        item.setMemberNo(genNo());
        int points = item.getPoints() == null ? 0 : item.getPoints();
        if (points < 0) {
            points = 0;
        }
        item.setPoints(points);
        item.setTotalPoints(points);
        item.setUsedPoints(0);
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return memberDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> edit(@RequestBody MallMember item) {
        if (item.getId() == null) {
            return R.fail("会员ID不能为空");
        }
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("会员姓名不能为空");
        }
        MallMember old = memberDao.selectOneById(item.getId());
        if (old == null) {
            return R.fail("会员不存在");
        }
        int oldPoints = old.getPoints() == null ? 0 : old.getPoints();
        int newPoints = item.getPoints() == null ? oldPoints : item.getPoints();
        if (newPoints < 0) {
            return R.fail("积分不能为负数");
        }
        item.setPoints(newPoints);
        item.setMemberNo(old.getMemberNo());
        item.setTotalPoints(old.getTotalPoints());
        item.setUsedPoints(old.getUsedPoints());
        if (newPoints != oldPoints) {
            int delta = newPoints - oldPoints;
            if (delta > 0) {
                item.setTotalPoints((old.getTotalPoints() == null ? 0 : old.getTotalPoints()) + delta);
            } else {
                item.setUsedPoints((old.getUsedPoints() == null ? 0 : old.getUsedPoints()) - delta);
            }
            addLog(item, delta, "调整", null, "编辑会员时调整积分");
        }
        return memberDao.update(item) > 0 ? R.ok() : R.fail();
    }

    /** 积分调整：changePoints 为正表示增加，为负表示扣减 */
    @PostMapping("/adjust")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> adjust(@RequestBody Map<String, Object> body) {
        Long memberId;
        Integer changePoints;
        try {
            memberId = body.get("memberId") == null ? null : Long.valueOf(body.get("memberId").toString());
            changePoints = body.get("changePoints") == null ? null : Integer.valueOf(body.get("changePoints").toString());
        } catch (NumberFormatException e) {
            return R.fail("积分参数格式不正确");
        }
        String remark = body.get("remark") == null ? "" : body.get("remark").toString();
        if (memberId == null || changePoints == null || changePoints == 0) {
            return R.fail("请填写调整积分");
        }
        MallMember member = memberDao.selectOneById(memberId);
        if (member == null) {
            return R.fail("会员不存在");
        }
        int before = member.getPoints() == null ? 0 : member.getPoints();
        int after = before + changePoints;
        if (after < 0) {
            return R.fail("扣减后积分不能为负数");
        }
        member.setPoints(after);
        if (changePoints > 0) {
            member.setTotalPoints((member.getTotalPoints() == null ? 0 : member.getTotalPoints()) + changePoints);
        } else {
            member.setUsedPoints((member.getUsedPoints() == null ? 0 : member.getUsedPoints()) - changePoints);
        }
        memberDao.update(member);
        addLog(member, changePoints, "调整", null, remark.isBlank() ? "管理员调整积分" : remark);
        return R.ok();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        Long orderCount = orderDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("member_id").eq(id)));
        if (orderCount != null && orderCount > 0) {
            return R.fail("该会员存在兑换订单，无法删除");
        }
        Long addressCount = addressDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("member_id").eq(id)));
        if (addressCount != null && addressCount > 0) {
            return R.fail("该会员存在收货地址，请先删除地址");
        }
        Long logCount = pointsLogDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("member_id").eq(id)));
        if (logCount != null && logCount > 0) {
            return R.fail("该会员存在积分流水，无法删除");
        }
        return memberDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private void addLog(MallMember member, int changePoints, String bizType, String bizNo, String remark) {
        MallPointsLog log = new MallPointsLog();
        log.setMemberId(member.getId());
        log.setMemberName(member.getName());
        log.setChangePoints(changePoints);
        log.setBeforePoints((member.getPoints() == null ? 0 : member.getPoints()) - changePoints);
        log.setAfterPoints(member.getPoints());
        log.setBizType(bizType);
        log.setBizNo(bizNo);
        log.setRemark(remark);
        log.setOperator(userHelper.currentName());
        log.setSys001(LocalDateTime.now());
        log.setSys005(1);
        pointsLogDao.insert(log);
    }

    private String genNo() {
        return "HY" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
}
