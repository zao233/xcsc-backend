package com.atcdi.xcsc.service;

import com.atcdi.xcsc.domain.FileCollection;
import com.atcdi.xcsc.domain.FilePathMapping;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 收藏Service接口
 *
 * @author atcdi
 * @date 2025-09-26
 */
public interface IFileCollectionService {
    /**
     * 查询收藏列表
     *
     * @param fileCollection 收藏
     * @return 收藏集合
     */
    List<FileCollection> selectFileCollectionList(FileCollection fileCollection);
    /**
     * 查询收藏
     *
     * @param id 收藏主键
     * @return 收藏
     */
    FileCollection selectFileCollectionById(Long id);
    /**
     * 新增收藏
     *
     * @param fileCollection 收藏
     * @return 结果
     */
    int insertFileCollection(FileCollection fileCollection);
    /**
     * 修改收藏
     *
     * @param fileCollection 收藏
     * @return 结果
     */
    int updateFileCollection(FileCollection fileCollection);
    /**
     * 批量删除收藏
     *
     * @param ids 需要删除的收藏主键集合
     * @return 结果
     */
    int deleteFileCollectionByIds(Long[] ids);
    /**
     * 删除收藏
     *
     * @param userId
     * @param fileId
     * @return 结果
     */
    int deleteFileCollection(Long userId,Long fileId);
}
