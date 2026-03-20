package com.atcdi.xcsc.mapper;

import com.atcdi.xcsc.domain.FilePathMapping;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 文件Mapper接口
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Mapper
public interface FilePathMappingMapper {
    /**
     * 查询文件
     *
     * @param id 文件主键
     * @return 文件
     */
    public FilePathMapping selectFilePathMappingById(Long id);

    /**
     * 根据部门id统计素材数量
     * @param deptId 部门id（对应 folder_path.company_id / 用户deptId）
     * @param authFolderBizIds 当前登录用户可见的文件夹bizId列表（null=不做权限过滤）
     */
    long countFilePathMappingByDeptId(@Param("deptId") Long deptId,
                                     @Param("authFolderBizIds") List<String> authFolderBizIds);

    // 按fileId列表+筛选+权限查文件
    List<FilePathMapping> selectFileListByFileIds(
            @Param("filePathMapping") FilePathMapping filePathMapping,
            @Param("fileIds") List<Long> fileIds,
            @Param("authFolderBizIds") List<String> authFolderBizIds
    );

    /**
     * 查询文件列表
     *
     * @param filePathMapping 文件
     * @return 文件集合
     */
    public List<FilePathMapping> selectFilePathMappingList(FilePathMapping filePathMapping);

    /**
     * 查询文件总数（同 selectFilePathMappingList 的动态条件与权限过滤）
     */
    long countFilePathMapping(FilePathMapping filePathMapping);

    public List<FilePathMapping> selectFilePathMappingWithOutAnnotation(FilePathMapping FilePathMapping);

    /**
     * 新增文件
     *
     * @param FilePathMapping 文件
     * @return 结果
     */
    public int insertFilePathMapping(FilePathMapping FilePathMapping);

    public int insertBatchFilePathMapping(@Param("filePathMappingList") List<FilePathMapping> filePathMappingList);

    /**
     * 修改文件
     *
     * @param FilePathMapping 文件
     * @return 结果
     */
    public int updateFilePathMapping(FilePathMapping FilePathMapping);

    /**
     * 删除文件
     *
     * @param id 文件主键
     * @return 结果
     */
    public int deleteFilePathMappingById(Long id);

    /**
     * 删除文件
     *
     * @param folderId 文件夹主键
     * @return 结果
     */
    public int deleteFilePathMappingByFolderIds(String[] folderId);

    List<String> selectMinioPathMappingByFolderIds(String[] folderIds);

    /**
     * 批量删除文件
     *
     * @param ids 需要删除的数据主键集合
     * @return 结果
     */
    public int deleteFilePathMappingByIds(Long[] ids);

    List<String> selectMinioPathMappingByIds(Long[] ids);

    List<FilePathMapping> selectFilePathMappingByIds(Long[] idList);

    /*
     * 首页按照时间查询文件列表
     */
    List<FilePathMapping> selectIndexFileList(
            @Param("companyId") Long companyId,
            @Param("startTime") Date startTime
    );

    /**
     * 按文件夹biz_id列表+时间，查询首页文件（仅操作file_path_mapping表）
     * @return 符合条件的文件列表
     */
    List<FilePathMapping> selectIndexFileByFolderIds(List<String> folderBizIds);

    List<FilePathMapping> selectFilePathMappingListByFolderId(String folderId);

    /**
     * 统计指定日期范围内的每日新增素材数量
     * @param startDate 开始日期
     * @param endDate 结束日期
     * @return 每日新增数量
     */
    long countDailyIncrease(@Param("startDate") Date startDate, @Param("endDate") Date endDate);

    /**
     * 统计各类型素材数量
     * @return 类型 - 数量映射
     */
    Map<String, Long> countMaterialByType();

    /**
     * 统计 AI 标注状态分布
     * @return 状态 - 数量映射
     */
    Map<String, Long> countMaterialByAnnotationStatus();

    /**
     * 统计本月新增素材数量
     * @param startDate 本月开始日期
     * @param endDate 本月结束日期
     * @return 本月新增素材总数
     */
    long countMaterialIncreaseCurrentMonth(@Param("startDate") Date startDate, @Param("endDate") Date endDate);

    /**
     * 统计本月素材上传量前十名（按创建人分组）
     * @param startDate 本月开始日期
     * @param endDate 本月结束日期
     * @return 创建人 - 数量映射列表（按数量降序）
     */
    List<Map<String, Object>> countTop10MaterialUploadsByUser(@Param("startDate") Date startDate, @Param("endDate") Date endDate);
}
