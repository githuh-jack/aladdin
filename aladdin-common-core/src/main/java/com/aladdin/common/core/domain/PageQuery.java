package com.aladdin.common.core.domain;

import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.Data;

import java.io.Serializable;

/**
 * 分页查询参数
 *
 * @author cles
 * @date 2026/04/30
 */
@Data
public class PageQuery implements Serializable {

    private int page = 1;

    @JsonAlias("pageSize")
    private int limit = 20;

    private String keyWord;

    private String sortInfo;

    /** 分页大小上限，防止单次查询过大 */
    public int getLimit() {
        if (limit <= 0) {
            return 20;
        }
        return Math.min(limit, 200);
    }

    public int getOffset() {
        return (Math.max(page, 1) - 1) * getLimit();
    }
}
