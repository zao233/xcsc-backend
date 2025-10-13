package com.atcdi.xcsc.service;

import com.atcdi.xcsc.domain.FolderPath;

import java.util.List;

/**
 * 板块Service接口
 *
 * @author atcdi
 * @date 2025-09-26
 */
public interface IFolderPathService {
    /**
     * 查询板块
     *
     * @param id 板块主键
     * @return 板块
     */
    public FolderPath selectFolderPathById(Long id);

    /**
     * 查询板块列表
     *
     * @param FolderPath 板块
     * @return 板块集合
     */
    public List<FolderPath> selectFolderPathList(FolderPath FolderPath);

    /**
     * 新增板块
     *
     * @param FolderPath 板块
     * @return 结果
     */
    public int insertFolderPath(FolderPath FolderPath);

    /**
     * 修改板块
     *
     * @param FolderPath 板块
     * @return 结果
     */
    public int updateFolderPath(FolderPath FolderPath);

    /**
     * 批量删除板块
     *
     * @param ids 需要删除的板块主键集合
     * @return 结果
     */
    public int deleteFolderPathByIds(Long[] ids);

    /**
     * 删除板块信息
     *
     * @param id 板块主键
     * @return 结果
     */
    public int deleteFolderPathById(Long id);
}
