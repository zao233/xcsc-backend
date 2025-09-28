package com.atcdi.xcsc.service;

import java.util.List;
import com.atcdi.xcsc.domain.Section;

/**
 * 板块Service接口
 * 
 * @author atcdi
 * @date 2025-09-26
 */
public interface ISectionService 
{
    /**
     * 查询板块
     * 
     * @param id 板块主键
     * @return 板块
     */
    public Section selectSectionById(Long id);

    /**
     * 查询板块列表
     * 
     * @param section 板块
     * @return 板块集合
     */
    public List<Section> selectSectionList(Section section);

    /**
     * 新增板块
     * 
     * @param section 板块
     * @return 结果
     */
    public int insertSection(Section section);

    /**
     * 修改板块
     * 
     * @param section 板块
     * @return 结果
     */
    public int updateSection(Section section);

    /**
     * 批量删除板块
     * 
     * @param ids 需要删除的板块主键集合
     * @return 结果
     */
    public int deleteSectionByIds(Long[] ids);

    /**
     * 删除板块信息
     * 
     * @param id 板块主键
     * @return 结果
     */
    public int deleteSectionById(Long id);
}
