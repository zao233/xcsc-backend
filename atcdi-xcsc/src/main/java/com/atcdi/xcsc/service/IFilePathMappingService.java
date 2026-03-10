package com.atcdi.xcsc.service;

import com.atcdi.common.core.domain.entity.SysUser;
import com.atcdi.xcsc.domain.FilePathMapping;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 文件Service接口
 *
 * @author atcdi
 * @date 2025-09-26
 */
public interface IFilePathMappingService {
    /**
     * 查询文件
     *
     * @param id 文件主键
     * @return 文件
     */
    public FilePathMapping selectFilePathMappingById(Long id);
    /**
     * 查询文件
     *
     * @param ids 文件主键
     * @return 文件
     */
    public List<String> selectMinioPathMappingByIds(Long[] ids);

    /*
    * 根据文件夹id查询文件列表
    *  @param folderId 文件夹id
     */
    List<FilePathMapping> selectFilePathMappingListByFolderId(String folderId);

    /**
     * 查询文件列表
     *
     * @param FilePathMapping 文件
     * @return 文件集合
     */
    public List<FilePathMapping> selectFilePathMappingList(FilePathMapping FilePathMapping);

    /**
     * 查询文件总数（同 /file/list 权限过滤逻辑）
     */
    long countFilePathMapping(FilePathMapping filePathMapping);

    /**
     * 根据部门id统计素材数量（沿用 /file/list 权限过滤逻辑）
     * 统计口径：部门(deptId) -> 该部门/companyId 归属的所有文件夹 -> file_path_mapping 数量
     * 超级管理员/STUDIO：不做权限过滤（仍按deptId统计）
     */
    long countFilePathMappingByDeptId(Long deptId);

    /**
     * 批量标注效果
     *
     * @return 文件集合
     */
    public List<FilePathMapping> BatchAiAnnotationByFilePathMapping(FilePathMapping filePathMapping);

    /**
     * 新增文件
     *
     * @param FilePathMapping 文件
     * @return 结果
     */
    public int insertFilePathMapping(FilePathMapping FilePathMapping) throws Exception;

    /**
     * 批量新增文件
     *
     * @param filePathMappingList 文件
     * @return 结果
     */
    public int insertBatchFilePathMapping(List<FilePathMapping> filePathMappingList) throws  Exception;

    /**
     * 修改文件
     *
     * @param FilePathMapping 文件
     * @return 结果
     */
    public int updateFilePathMapping(FilePathMapping FilePathMapping) throws Exception;

    /**
     * 批量删除文件
     *
     * @param ids 需要删除的文件主键集合
     * @return 结果
     */
    public int deleteFilePathMappingByIds(Long[] ids) throws Exception;

    /**
     * 删除文件信息
     *
     * @param id 文件主键
     * @return 结果
     */
    public int deleteFilePathMappingById(Long id);

    /**
     * 根据id批量查询
     *
     * @param idList
     * @return 结果
     */
    List<FilePathMapping> selectFilePathMappingByIds(Long[] idList);

    /**
     * 首页分组查询文件列表
     *
     * @return 文件集合
     */
    Map<LocalDate, List<FilePathMapping>> selectIndexFileMap(SysUser user);

    /**
     * 按文件ID列表查询文件详情（带筛选条件+文件夹权限过滤）
     * @param filePathMapping 筛选条件（文件名/类型/日期等，和/file/list一致）
     * @param fileIds 要查询的文件ID列表
     * @return 符合条件的文件列表
     */
    List<FilePathMapping> selectFileListByFileIds(FilePathMapping filePathMapping, List<Long> fileIds);
}
