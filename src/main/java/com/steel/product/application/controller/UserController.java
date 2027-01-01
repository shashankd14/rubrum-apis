package com.steel.product.application.controller;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import javax.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.steel.product.application.dto.admin.ChangePasswordRequest;
import com.steel.product.application.dto.admin.CreateUserRequest;
import com.steel.product.application.dto.admin.UserResponseDto;
import com.steel.product.application.entity.AdminUserEntity;
import com.steel.product.application.exception.MockException;
import com.steel.product.application.oauth.service.UserInfoService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.log4j.Log4j2;

@RestController
@CrossOrigin
@Log4j2
@Tag(name = "User Controller", description = "User Controller")
@RequestMapping("/user")
public class UserController
{
    @Autowired
    private UserInfoService userService;

    @GetMapping( "/getAll" )
    public ResponseEntity<Object> getAllUser( @RequestHeader HttpHeaders requestHeader )
	{
    	log.info("ingetAllUser ");
		ResponseEntity<Object> response = null;

		List<UserResponseDto> userInfos = null;
		try {
			userInfos = userService.getAllActiveUserInfo().stream().map(UserResponseDto::valueOf).collect(Collectors.toList());
		} catch (Exception e) {
			response = new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"" + e.getMessage() + "\"}", new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR);
		}

		response = new ResponseEntity<>(userInfos, new HttpHeaders(), HttpStatus.OK);
		return response;
	}

    @PostMapping( "/signup" )
    public UserResponseDto signup( @RequestBody CreateUserRequest userRecord ) throws MockException
    {
    	AdminUserEntity existingUser = userService.getUserEntityByUserName( userRecord.getUserName() );
        if ( existingUser == null ) {
        	AdminUserEntity existingUser1 = userService.getUserEntityByEmail( userRecord.getEmailId() );
			if (existingUser1 != null) {
				List<String> errors = new ArrayList<>();
				errors.add("Email Id is already mapped with other user");
				throw new MockException("MSG-0005", errors);
			}
            return UserResponseDto.valueOf( userService.addUser( userRecord ) );
        } else {
        	List<String> errors = new ArrayList<>();
			errors.add( "User is already available" );
			throw new MockException("MSG-0006", errors);
        }
    }

    @PutMapping( "/update" )
    public UserResponseDto updateUser( @RequestBody CreateUserRequest userRecord )
    {
        return UserResponseDto.valueOf( userService.addUser( userRecord ) );
    }

	/** Changes the logged-in user's own password; the old password is required. */
	@PutMapping("/changePassword")
	public UserResponseDto updateUserPassword(@RequestBody ChangePasswordRequest request) throws MockException {
		try {
			String userName = SecurityContextHolder.getContext().getAuthentication().getName();
			return UserResponseDto.valueOf(userService.changePassword(userName, request));
		} catch (MockException e) {
			throw e;
		} catch (Exception e) {

			List<String> errors = new ArrayList<>();
			errors.add("Please Enter valid data.");
			throw new MockException("MSG-0007", errors);

		}

	}

    @PutMapping( "/changeRole/{id}" )
    public UserResponseDto updateUserRole( @RequestBody AdminUserEntity userRecord, @PathVariable Integer id )
    {
        return UserResponseDto.valueOf( userService.updateRole( id, userRecord ) );
    }

    @DeleteMapping( "/{id}" )
    public void deleteUser( @PathVariable Integer id ) throws MockException
    {
        try {
			userService.deleteUser( id );
		} catch (Exception e) {

        	List<String> errors = new ArrayList<>();
			errors.add( "Please Enter valid data." );
			throw new MockException("MSG-0007", errors);
        
		}
    }

    @GetMapping( "/{id}" )
    public ResponseEntity< UserResponseDto > getUserById(HttpServletRequest request, @PathVariable Integer id )
    {
    	
        AdminUserEntity AdminUserEntity = userService.getUserInfoById( id );
        if ( AdminUserEntity == null )
        {
            return new ResponseEntity<>( HttpStatus.NO_CONTENT );
        }
        return new ResponseEntity<>( UserResponseDto.valueOf( AdminUserEntity ), HttpStatus.OK );
    }

    @RequestMapping( "/me" )
    public ResponseEntity< UserResponseDto > profile()
    {
        User user = ( User ) SecurityContextHolder.getContext().getAuthentication().getPrincipal();

        AdminUserEntity profile = userService.getUserEntityByUserName( user.getUsername() );

        return ResponseEntity.ok( UserResponseDto.valueOf( profile ) );
    }
}
