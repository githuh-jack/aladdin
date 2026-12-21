package com.aladdin.system.mall.dao;

import com.aladdin.common.db.base.BaseDao;
import com.aladdin.system.mall.entity.MallMember;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface MallMemberDao extends BaseDao<MallMember> {

    /** 原子扣减积分，返回0表示积分不足或会员不存在 */
    @Update("UPDATE mall_member SET points = points - #{points}, used_points = used_points + #{points} " +
            "WHERE id = #{id} AND sys005 = 1 AND points >= #{points}")
    int deductPoints(@Param("id") Long id, @Param("points") int points);

    /** 原子返还积分，已用积分不低于0 */
    @Update("UPDATE mall_member SET points = points + #{points}, " +
            "used_points = GREATEST(used_points - #{points}, 0) " +
            "WHERE id = #{id} AND sys005 = 1")
    int refundPoints(@Param("id") Long id, @Param("points") int points);
}
