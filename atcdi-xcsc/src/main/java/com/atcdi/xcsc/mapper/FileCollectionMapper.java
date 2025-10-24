package com.atcdi.xcsc.mapper;

import com.atcdi.xcsc.domain.FileCollection;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 收藏Mapper接口
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Mapper
public interface FileCollectionMapper {
    /**
     * 查询收藏
     *
     * @param id 收藏主键
     * @return 收藏
     */
    public FileCollection selectFileCollectionById(Long id);

    /**
     * 查询收藏列表
     *
     * @param FileCollection 收藏
     * @return 收藏集合
     */
    public List<FileCollection> selectFileCollectionList(FileCollection FileCollection);


    /**
     * 新增收藏
     *
     * @param FileCollection 收藏
     * @return 结果
     */
    public int insertFileCollection(FileCollection FileCollection);

    public int insertBatchFileCollection(@Param("fileCollectionList") List<FileCollection> fileCollectionList);

    /**
     * 修改收藏
     *
     * @param FileCollection 收藏
     * @return 结果
     */
    public int updateFileCollection(FileCollection FileCollection);

    /**
     * 删除收藏
     *
     * @param userId
     * @param fileId
     * @return 结果
     */
    public int deleteFileCollection(@Param("userId") Long userId,@Param("fileId") Long fileId);



    /**
     * 批量删除收藏
     *
     * @param ids 需要删除的数据主键集合
     * @return 结果
     */
    public int deleteFileCollectionByIds(Long[] ids);

}
