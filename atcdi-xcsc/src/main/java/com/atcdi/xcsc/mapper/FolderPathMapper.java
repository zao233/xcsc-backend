package com.atcdi.xcsc.mapper;

import com.atcdi.xcsc.domain.FolderPath;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 板块Mapper接口
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Mapper
public interface FolderPathMapper {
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
     * 删除板块
     *
     * @param id 板块主键
     * @return 结果
     */
    public int deleteFolderPathById(Long id);

    /**
     * 批量删除板块
     *
     * @param ids 需要删除的数据主键集合
     * @return 结果
     */
    public int deleteFolderPathByIds(Long[] ids);
}
