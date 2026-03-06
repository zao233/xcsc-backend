package com.atcdi.xcsc.mapper;

import com.atcdi.xcsc.domain.FolderPath;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 文件夹Mapper接口
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Mapper
public interface FolderPathMapper {
    /**
     * 查询文件夹
     *
     * @param id 文件夹主键
     * @return 文件夹
     */
    public FolderPath selectFolderPathById(Long id);

    /**
     * 查询文件夹
     *
     * @param bizId 文件夹id
     * @return 文件夹
     */
    FolderPath selectFolderPathByBizId(String bizId);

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
     * 删除文件夹
     *
     * @param id 文件夹主键
     * @return 结果
     */
    public int deleteFolderPathById(Long id);

    /**
     * 批量删除文件夹
     *
     * @param bizIds 需要删除的数据主键集合
     * @return 结果
     */
    public int deleteFolderPathByIds(String[] bizIds);

    /**
     * 按公司ID（用户deptId）查询归属的所有文件夹biz_id
     * @param companyId 公司ID=用户deptId
     * @return 文件夹biz_id列表（字符串类型，和file.folder_id匹配）
     */
    List<String> selectFolderBizIdListByCompanyId(@Param("companyId") Long companyId);

    // ==================== 新增字段相关查询方法 ====================

    /**
     * 根据公司ID查询一级文件夹
     *
     * @param companyId 公司ID
     * @return 文件夹列表
     */
    List<FolderPath> selectFolderPathByCompanyId(Long companyId);

    /**
     * 查询权限根文件夹
     *
     * @param isPermissionRoot 是否权限根 1=是
     * @return 文件夹列表
     */
    List<FolderPath> selectPermissionRootFolders(Integer isPermissionRoot);

    /**
     * 查询共享文件夹
     *
     * @param isShared 是否共享 1=是
     * @return 文件夹列表
     */
    List<FolderPath> selectSharedFolders(Integer isShared);

    /**
     * 查询共享文件夹（is_shared=1 且 pid!=0）
     */
    List<FolderPath> selectSharedNotRootFolders(String shareFolderBizId);

    /**
     * 根据层级查询文件夹
     *
     * @param folderLevel 层级 1=板块, 2=分类
     * @return 文件夹列表
     */
    List<FolderPath> selectFolderByLevel(Integer folderLevel);

    /**
     * 根据父ID查询子文件夹
     *
     * @param pid 父文件夹bizId
     * @return 子文件夹列表
     */
    List<FolderPath> selectChildFoldersByPid(String pid);
}
