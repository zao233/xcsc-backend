package com.atcdi.xcsc.service;

import com.atcdi.xcsc.domain.FileCollection;

import java.util.List;

public interface IFileCollectionService {
    // ========== 原有方法全部保留 ==========
    List<FileCollection> selectFileCollectionList(FileCollection fileCollection);

    FileCollection selectFileCollectionById(Long id);

    int insertFileCollection(FileCollection fileCollection);

    int updateFileCollection(FileCollection fileCollection);

    public int deleteFileCollection(Long userId, Long fileId);

    public int deleteFileCollectionByIds(Long[] ids);

    // ========== 新增方法（按实现类补充） ==========
    /**
     * 获取当前登录用户的收藏文件ID列表
     */
    List<Long> selectCollectFileIdsByCurrentUser();

    /**
     * 新增收藏（带幂等）
     */
    int addFileCollect(Long fileId);

    /**
     * 判断指定用户是否收藏指定文件
     */
    public boolean isFileCollected(Long userId, Long fileId);

    /**
     * 判断当前登录用户是否收藏指定文件
     */
    boolean isFileCollectedByCurrentUser(Long fileId);

    /**
     * 当前登录用户取消收藏
     */
    int cancelFileCollectByCurrentUser(Long fileId);
}