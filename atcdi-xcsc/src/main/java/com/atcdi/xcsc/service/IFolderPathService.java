package com.atcdi.xcsc.service;

import com.atcdi.xcsc.domain.FolderPath;

import java.util.List;

/**
 * 文件夹Service接口
 *
 * @author atcdi
 * @date 2025-09-26
 */
public interface IFolderPathService {
    /**
     * 查询文件夹
     *
     * @param id 文件夹主键
     * @return 文件夹
     */
    public FolderPath selectFolderPathById(Long id);

    /**
     * 查询文件夹列表
     *
     * @param FolderPath 文件夹
     * @return 文件夹集合
     */
    public List<FolderPath> selectFolderPathList(FolderPath FolderPath);

    /**
     * 新增文件夹
     *
     * @param FolderPath 文件夹
     * @return 结果
     */
    public int insertFolderPath(FolderPath FolderPath);

    /**
     * 修改文件夹
     *
     * @param FolderPath 文件夹
     * @return 结果
     */
    public int updateFolderPath(FolderPath FolderPath);

    /**
     * 批量删除文件夹
     *
     * @param bizIds 需要删除的文件夹主键集合
     * @return 结果
     */
    public int deleteFolderPathByBizIds(String[] bizIds);

    /**
     * 删除文件夹信息
     *
     * @param id 文件夹主键
     * @return 结果
     */
    public int deleteFolderPathById(Long id);
}
