package com.atomtraveler.mapper;

import com.atomtraveler.domain.UserAccount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface UserAccountMapper {

    UserAccount findByUsername(@Param("username") String username);

    UserAccount findById(@Param("id") Long id);

    List<UserAccount> findAll();

    List<String> findRoleCodesByUserId(@Param("userId") Long userId);

    List<String> findPermissionCodesByUserId(@Param("userId") Long userId);

    int insertUser(UserAccount user);

    int insertUserRole(@Param("userId") Long userId, @Param("roleCode") String roleCode);

    int updateAcademicAccess(@Param("id") Long id,
                             @Param("academicAccess") boolean academicAccess,
                             @Param("expiresAt") LocalDateTime expiresAt,
                             @Param("updatedBy") Long updatedBy);

    int updateStatus(@Param("id") Long id,
                     @Param("status") String status,
                     @Param("updatedBy") Long updatedBy);

    int updatePassword(@Param("id") Long id,
                       @Param("passwordHash") String passwordHash,
                       @Param("updatedBy") Long updatedBy);

    long countActiveAdmins();
}
