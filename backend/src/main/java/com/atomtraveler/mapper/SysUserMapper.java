package com.atomtraveler.mapper;

import com.atomtraveler.domain.SysUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SysUserMapper {

    SysUser findByUsername(@Param("username") String username);

    SysUser findById(@Param("id") Long id);

    List<SysUser> findAll();

    List<String> findRoleCodesByUserId(@Param("userId") Long userId);

    List<String> findPermissionCodesByUserId(@Param("userId") Long userId);

    int insertUser(SysUser user);

    int updateEnabled(@Param("id") Long id, @Param("enabled") boolean enabled);

    int deleteUser(@Param("id") Long id);

    int deleteUserRoles(@Param("userId") Long userId);

    int insertUserRole(@Param("userId") Long userId, @Param("roleCode") String roleCode);
}
