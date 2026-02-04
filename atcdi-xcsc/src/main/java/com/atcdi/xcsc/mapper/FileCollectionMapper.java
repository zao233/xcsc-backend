package com.atcdi.xcsc.mapper;

import com.atcdi.xcsc.domain.FileCollection;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface FileCollectionMapper {
    // ========== 原有方法全部保留 ==========
    List<FileCollection> selectFileCollectionList(FileCollection fileCollection);

    FileCollection selectFileCollectionById(Long id);

    int insertFileCollection(FileCollection fileCollection);

    int updateFileCollection(FileCollection fileCollection);

    public int deleteFileCollection(@Param("userId") Long userId, @Param("fileId") Long fileId);

    public int deleteFileCollectionByIds(Long[] ids);

    // ========== 新增3个方法 ==========
    /**
     * 按用户ID查收藏的fileId列表
     */
    List<Long> selectCollectFileIdsByUserId(@Param("userId") Long userId);

    /**
     * 查用户是否收藏了文件（返回数量）
     */
    Integer selectFileCollectionCount(@Param("userId") Long userId, @Param("fileId") Long fileId);
}