package com.aladdin.system.train.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.train.dao.TrEnrollDao;
import com.aladdin.system.train.dao.TrUserDao;
import com.aladdin.system.train.entity.TrEnroll;
import com.aladdin.system.train.entity.TrUser;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static com.aladdin.system.train.entity.table.TrEnrollTableDef.TR_ENROLL;
import static com.aladdin.system.train.entity.table.TrUserTableDef.TR_USER;

/**
 * 培训系统-账号管理(老师/财务/学员)
 *
 * @author cles
 * @date 2026/12/15
 */
@RestController
@RequestMapping("/tr/user")
public class TrUserController {

    private final TrUserDao trUserDao;
    private final TrEnrollDao trEnrollDao;
    private final PasswordEncoder passwordEncoder;
    private final TrAuthHelper auth;

    public TrUserController(TrUserDao trUserDao, TrEnrollDao trEnrollDao,
                            PasswordEncoder passwordEncoder, TrAuthHelper auth) {
        this.trUserDao = trUserDao;
        this.trEnrollDao = trEnrollDao;
        this.passwordEncoder = passwordEncoder;
        this.auth = auth;
    }

    @GetMapping("/page")
    public R<PageResult<TrUser>> page(PageQuery pageQuery,
                                      @RequestParam(required = false) String keyword,
                                      @RequestParam(required = false) String role,
                                      @RequestParam(required = false) Integer status) {
        auth.requireRole("teacher", "finance");
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.and(TR_USER.USERNAME.like(keyword).or(TR_USER.REAL_NAME.like(keyword)));
        }
        if (role != null && !role.isEmpty()) {
            wrapper.and(TR_USER.ROLE.eq(role));
        }
        if (status != null) {
            wrapper.and(TR_USER.STATUS.eq(status));
        }
        wrapper.orderBy(TR_USER.ID, false);
        Page<TrUser> page = trUserDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        boolean admin = auth.isAdmin();
        page.getRecords().forEach(u -> {
            u.setPassword(null);
            if (!admin) {
                u.setPhone(null);
            }
        });
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/list")
    public R<List<TrUser>> list(@RequestParam(required = false) String role) {
        auth.requireRole("teacher", "finance");
        boolean admin = auth.isAdmin();
        QueryWrapper wrapper = QueryWrapper.create().where(TR_USER.STATUS.eq(1));
        if (role != null && !role.isEmpty()) {
            wrapper.and(TR_USER.ROLE.eq(role));
        }
        wrapper.orderBy(TR_USER.ID, true);
        List<TrUser> list = trUserDao.selectListByQuery(wrapper);
        list.forEach(u -> {
            u.setPassword(null);
            if (!admin) {
                u.setPhone(null);
            }
        });
        return R.ok(list);
    }

    @PostMapping
    public R<Void> save(@RequestBody TrUser user) {
        auth.requireRole("teacher");
        if (user.getUsername() == null || user.getUsername().trim().isEmpty()) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "用户名不能为空");
        }
        Long count = trUserDao.selectCountByQuery(QueryWrapper.create()
                .where(TR_USER.USERNAME.eq(user.getUsername().trim())));
        if (count != null && count > 0) {
            return R.fail(GlobalErrorCode.DATA_DUPLICATE.getCode(), "用户名已存在");
        }
        if (user.getPassword() == null || user.getPassword().length() < 6) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "密码至少6位");
        }
        user.setId(null);
        user.setUsername(user.getUsername().trim());
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        user.setSys001(LocalDateTime.now());
        user.setSys005(1);
        if (user.getRole() == null || user.getRole().isEmpty()) {
            user.setRole("student");
        }
        if (user.getStatus() == null) {
            user.setStatus(1);
        }
        return trUserDao.insert(user) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody TrUser user) {
        auth.requireRole("teacher");
        if (user.getId() == null || trUserDao.selectOneById(user.getId()) == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        user.setPassword(null);
        user.setUsername(null);
        return trUserDao.update(user) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/reset-pwd/{id}")
    public R<Void> resetPwd(@PathVariable Long id, @RequestBody Map<String, String> body) {
        auth.requireRole("teacher");
        String password = body.get("password");
        if (password == null || password.length() < 6) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "密码至少6位");
        }
        TrUser user = new TrUser();
        user.setId(id);
        user.setPassword(passwordEncoder.encode(password));
        return trUserDao.update(user) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        auth.requireRole("teacher");
        Long activeEnrolls = trEnrollDao.selectCountByQuery(QueryWrapper.create()
                .where(TR_ENROLL.STUDENT_ID.eq(id)).and(TR_ENROLL.STATUS.in(0, 1)));
        if (activeEnrolls != null && activeEnrolls > 0) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该学员有在读/待缴费报名，不能删除，请先结课或退费");
        }
        return trUserDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }
}
