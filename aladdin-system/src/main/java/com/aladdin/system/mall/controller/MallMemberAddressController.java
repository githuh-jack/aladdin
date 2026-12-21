package com.aladdin.system.mall.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.mall.dao.MallMemberAddressDao;
import com.aladdin.system.mall.dao.MallMemberDao;
import com.aladdin.system.mall.entity.MallMember;
import com.aladdin.system.mall.entity.MallMemberAddress;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

/**
 * 积分兑换商城-会员地址
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/mall/address")
public class MallMemberAddressController {

    private final MallMemberAddressDao addressDao;
    private final MallMemberDao memberDao;

    public MallMemberAddressController(MallMemberAddressDao addressDao, MallMemberDao memberDao) {
        this.addressDao = addressDao;
        this.memberDao = memberDao;
    }

    @GetMapping("/page")
    public R<PageResult<MallMemberAddress>> page(PageQuery pageQuery,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) Long memberId) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("member_name").like(keyword)
                    .or(new QueryColumn("contact_name").like(keyword))
                    .or(new QueryColumn("phone").like(keyword))
                    .or(new QueryColumn("detail_address").like(keyword)));
        }
        if (memberId != null) {
            wrapper.and(new QueryColumn("member_id").eq(memberId));
        }
        wrapper.orderBy(new QueryColumn("is_default"), false).orderBy(new QueryColumn("id"), false);
        Page<MallMemberAddress> page = addressDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @PostMapping
    @Transactional(rollbackFor = Exception.class)
    public R<Void> create(@RequestBody MallMemberAddress item) {
        R<Void> check = validate(item);
        if (check != null) {
            return check;
        }
        MallMember member = memberDao.selectOneById(item.getMemberId());
        if (member == null) {
            return R.fail("会员不存在");
        }
        item.setId(null);
        item.setMemberName(member.getName());
        item.setIsDefault(item.getIsDefault() == null ? 0 : item.getIsDefault());
        if (item.getIsDefault() == 1) {
            clearDefault(member.getId(), null);
        } else {
            Long count = addressDao.selectCountByQuery(QueryWrapper.create()
                    .and(new QueryColumn("member_id").eq(member.getId())));
            if (count == null || count == 0) {
                item.setIsDefault(1);
            }
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return addressDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> edit(@RequestBody MallMemberAddress item) {
        if (item.getId() == null) {
            return R.fail("地址ID不能为空");
        }
        R<Void> check = validate(item);
        if (check != null) {
            return check;
        }
        MallMember member = memberDao.selectOneById(item.getMemberId());
        if (member == null) {
            return R.fail("会员不存在");
        }
        item.setMemberName(member.getName());
        if (item.getIsDefault() != null && item.getIsDefault() == 1) {
            clearDefault(member.getId(), item.getId());
        }
        return addressDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/{id}/default")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> setDefault(@PathVariable Long id) {
        MallMemberAddress address = addressDao.selectOneById(id);
        if (address == null) {
            return R.fail("地址不存在");
        }
        clearDefault(address.getMemberId(), id);
        address.setIsDefault(1);
        return addressDao.update(address) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> remove(@PathVariable Long id) {
        MallMemberAddress address = addressDao.selectOneById(id);
        if (address == null) {
            return R.fail("地址不存在");
        }
        if (addressDao.deleteById(id) <= 0) {
            return R.fail();
        }
        if (address.getIsDefault() != null && address.getIsDefault() == 1) {
            MallMemberAddress next = addressDao.selectOneByQuery(QueryWrapper.create()
                    .and(new QueryColumn("member_id").eq(address.getMemberId()))
                    .and(new QueryColumn("id").ne(id))
                    .orderBy(new QueryColumn("id"), true)
                    .limit(1));
            if (next != null) {
                next.setIsDefault(1);
                addressDao.update(next);
            }
        }
        return R.ok();
    }

    private R<Void> validate(MallMemberAddress item) {
        if (item.getMemberId() == null) {
            return R.fail("请选择会员");
        }
        if (item.getContactName() == null || item.getContactName().isBlank()) {
            return R.fail("收货人不能为空");
        }
        if (item.getPhone() == null || item.getPhone().isBlank()) {
            return R.fail("联系电话不能为空");
        }
        if (item.getDetailAddress() == null || item.getDetailAddress().isBlank()) {
            return R.fail("详细地址不能为空");
        }
        return null;
    }

    private void clearDefault(Long memberId, Long excludeId) {
        MallMemberAddress update = new MallMemberAddress();
        update.setIsDefault(0);
        QueryWrapper wrapper = QueryWrapper.create()
                .where(new QueryColumn("member_id").eq(memberId))
                .and(new QueryColumn("is_default").eq(1));
        if (excludeId != null) {
            wrapper.and(new QueryColumn("id").ne(excludeId));
        }
        addressDao.updateByQuery(update, wrapper);
    }
}
