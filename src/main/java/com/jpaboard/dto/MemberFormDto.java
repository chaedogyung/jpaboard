package com.jpaboard.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import org.hibernate.validator.constraints.Length;

@Data
public class MemberFormDto {

    @NotBlank(message = "아이디는 필수 입력 값입니다.")
    @Length(min = 3, max = 30, message = "아이디는 3자 이상 30자 이하로 입력해주세요.")
    @Pattern(regexp = "^[a-zA-Z0-9_]+$", message = "아이디는 영문, 숫자, 밑줄(_)만 사용할 수 있습니다.")
    private String userid;

    @NotBlank(message = "이름은 필수 입력 값입니다.")
    @Length(min = 2, max = 30, message = "이름은 2자 이상 30자 이하로 입력해주세요.")
    private String username;

    @NotBlank(message = "이메일은 필수 입력 값입니다.")
    @Email(message = "올바른 이메일 형식으로 입력해주세요.")
    private String useremail;

    @NotBlank(message = "비밀번호는 필수 입력 값입니다.")
    @Length(min = 8, max = 64, message = "비밀번호는 8자 이상 64자 이하로 입력해주세요.")
    private String userpass;

    private String useraddress;
}
