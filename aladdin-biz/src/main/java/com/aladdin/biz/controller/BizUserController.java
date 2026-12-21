package com.aladdin.biz.controller;

import com.aladdin.biz.dao.BizCoinDao;
import com.aladdin.biz.dao.BizDiaryDao;
import com.aladdin.biz.dao.BizFriendDao;
import com.aladdin.biz.dao.BizLetterDao;
import com.aladdin.biz.dao.BizOrderDao;
import com.aladdin.biz.dao.BizUserDao;
import com.aladdin.biz.dao.BizUserStampItemDao;
import com.aladdin.biz.entity.BizCoin;
import com.aladdin.biz.entity.BizUser;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.common.core.domain.PageQuery;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 传信纸船用户管理(管理端)
 *
 * @author cles
 * @date 2026/09/28
 */
@RestController
@RequestMapping("/biz/user")
public class BizUserController {

    @Autowired
    private BizUserDao userDao;
    @Autowired
    private BizCoinDao coinDao;
    @Autowired
    private BizOrderDao orderDao;
    @Autowired
    private BizLetterDao letterDao;
    @Autowired
    private BizFriendDao friendDao;
    @Autowired
    private BizDiaryDao diaryDao;
    @Autowired
    private BizUserStampItemDao stampItemDao;

    /** 管理员: 用户详情与基础统计 */
    @GetMapping("/admin/{id}")
    @PreAuthorize("hasRole('ROLE_admin')")
    public R<Map<String, Object>> adminDetail(@PathVariable Long id) {
        BizUser user = userDao.selectOneById(id);
        if (user == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND);
        }
        user.setPassword(null);
        BizCoin coin = coinDao.selectByUserId(id);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("user", user);
        data.put("balance", coin == null ? 0 : coin.getBalance());
        data.put("orderCount", zero(orderDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("user_id").eq(id)))));
        data.put("sentLetterCount", zero(letterDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("sender_id").eq(id)))));
        data.put("receivedLetterCount", zero(letterDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("receiver_id").eq(id)))));
        data.put("friendCount", zero(friendDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("user_id").eq(id)))));
        data.put("diaryCount", zero(diaryDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("user_id").eq(id)))));
        data.put("stampCount", zero(stampItemDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("user_id").eq(id))
                .and(new QueryColumn("status").eq(1)))));
        return R.ok(data);
    }

    private long zero(Long value) {
        return value == null ? 0 : value;
    }

    /**
     * 管理员: 用户列表(支持 账号/笔名/编号 关键字，不返回密码)
     */
    @GetMapping("/admin/list")
    @PreAuthorize("hasRole('ROLE_admin')")
    public R<PageResult<BizUser>> adminList(PageQuery pageQuery,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) Integer status) {
        List<BizUser> list = userDao.selectAdminList(keyword, status,
                pageQuery.getOffset(), pageQuery.getLimit());
        long total = userDao.countAdminList(keyword, status);
        list.forEach(u -> u.setPassword(null));
        return R.ok(new PageResult<>(pageQuery.getPage(), pageQuery.getLimit(), total, list));
    }

    /** 管理员: 冻结用户(状态置0，无法登录) */
    @PostMapping("/admin/freeze/{id}")
    @PreAuthorize("hasRole('ROLE_admin')")
    public R<Void> freeze(@PathVariable Long id) {
        BizUser user = userDao.selectOneById(id);
        if (user == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND);
        }
        BizUser update = new BizUser();
        update.setId(id);
        update.setStatus(0);
        userDao.update(update);
        return R.ok();
    }

    /** 管理员: 解冻用户(状态置1) */
    @PostMapping("/admin/unfreeze/{id}")
    @PreAuthorize("hasRole('ROLE_admin')")
    public R<Void> unfreeze(@PathVariable Long id) {
        BizUser user = userDao.selectOneById(id);
        if (user == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND);
        }
        BizUser update = new BizUser();
        update.setId(id);
        update.setStatus(1);
        userDao.update(update);
        return R.ok();
    }

    /** 管理员: 删除用户(全局逻辑删除) */
    @PostMapping("/admin/remove/{id}")
    @PreAuthorize("hasRole('ROLE_admin')")
    public R<Void> remove(@PathVariable Long id) {
        BizUser user = userDao.selectOneById(id);
        if (user == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND);
        }
        userDao.deleteById(id);
        return R.ok();
    }
}
