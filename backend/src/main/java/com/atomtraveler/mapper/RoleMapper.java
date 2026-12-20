package com.atomtraveler.mapper;

import com.atomtraveler.domain.Permission;
import com.atomtraveler.domain.Role;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface RoleMapper {

    List<Role> findAll();

    Role findByCode(@Param("code") String code);

    List<Permission> findPermissionsByRoleId(@Param("roleId") Long roleId);
}
