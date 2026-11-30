package io.github.logos_api.common.exception;

import io.github.logos_api.common.config.ClientIpResolver;
import io.github.logos_api.dto.ErrorResponseDTO;
import io.github.logos_api.common.config.LogSanitizer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.ui.Model;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 애플리케이션 전역 예외를 처리하는 핸들러.
 * <p>
 * 예외 종류에 따라 로그 레벨을 구분하여 기록하고,
 * /api/** 경로는 JSON 에러 응답, 그 외 경로는 에러 페이지를 렌더링한다.
 * </p>
 */
@Slf4j
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final String API_PREFIX = "/api/";



    /**
     * 요청 URI가 API 경로인지 판별한다.
     *
     * @param request HTTP 요청 객체
     * @return API 경로 여부
     */
    private boolean isApiRequest(HttpServletRequest request) {
        return request.getRequestURI().startsWith(API_PREFIX);
    }

    /**
     * 존재하지 않는 경로 접근 시 발생하는 예외를 처리한다. (404)
     * <p>
     * 봇의 취약점 스캔으로도 흔히 발생하므로 {@code info} 레벨로 기록한다.
     * {@code warn}으로 남기면 error.log가 스캐너 요청으로 덮여 실제 장애가 묻힌다.
     * 어떤 IP가 무엇을 긁었는지는 이 줄과 page-access.log의 {@code status=404}로 확인한다.
     * API 경로: JSON 에러 응답 반환
     * 그 외 경로: 에러 페이지 렌더링
     * </p>
     *
     * @param request HTTP 요청 객체
     * @param e       발생한 예외
     * @param model   에러 정보를 뷰에 전달하기 위한 모델
     * @return API 요청 시 JSON 응답, 그 외 에러 뷰 이름
     */
    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public Object handleNotFound(HttpServletRequest  request, Exception e, Model model) {
        log.info("[404] ip={} uri={} ua={}", ClientIpResolver.resolve(request), LogSanitizer.sanitize(request.getRequestURI()), LogSanitizer.userAgent(request));
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ErrorResponseDTO.of(HttpStatus.NOT_FOUND.getReasonPhrase(),
                            "요청하신 주소가 없습니다. 사용할 수 있는 경로는 https://logos-api.com/docs 에 있습니다."));
        }
        model.addAttribute("status", 404);
        model.addAttribute("title", "페이지를 찾을 수 없습니다");
        model.addAttribute("message", "요청하신 주소가 없거나 이동되었습니다.");
        return "error/error";
    }

    /**
     * 요청한 자원이 없을 때를 처리한다. (404)
     * <p>
     * API 경로: 판정한 서비스의 안내 문구를 그대로 담은 JSON 에러 응답 반환
     * 그 외 경로: 사람에게는 서비스 내부 문구 대신 일반 안내를 보여 주는 에러 페이지 렌더링
     * </p>
     *
     * @param request HTTP 요청 객체
     * @param e       발생한 예외
     * @param model   에러 정보를 뷰에 전달하기 위한 모델
     * @return API 요청 시 JSON 응답, 그 외 에러 뷰 이름
     */
    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(ResourceNotFoundException.class)
    public Object handleResourceNotFound(HttpServletRequest request, ResourceNotFoundException e, Model model) {
        log.info("[404] ip={} uri={} 사유={}", ClientIpResolver.resolve(request), LogSanitizer.sanitize(request.getRequestURI()), e.getMessage());
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ErrorResponseDTO.of(HttpStatus.NOT_FOUND.getReasonPhrase(), e.getMessage()));
        }
        model.addAttribute("status", 404);
        model.addAttribute("title", "페이지를 찾을 수 없습니다");
        model.addAttribute("message", "요청하신 주소가 없거나 이동되었습니다.");
        return "error/error";
    }

    /**
     * 요청 값이 잘못된 경우를 처리한다. (400)
     * <p>
     * 호출한 쪽이 고쳐 다시 보낼 수 있으므로 서비스가 정한 안내 문구를 그대로 내보낸다.
     * 값을 검사하는 곳이 API 경로뿐이라 JSON으로만 응답한다.
     * </p>
     *
     * @param e 발생한 예외
     * @return 400 JSON 응답
     */
    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ErrorResponseDTO> handleBadRequest(BadRequestException e) {
        return ResponseEntity.badRequest()
                .body(ErrorResponseDTO.of(HttpStatus.BAD_REQUEST.getReasonPhrase(), e.getMessage()));
    }

    /**
     * 하루 키 발급 한도를 넘은 경우를 처리한다. (429)
     * <p>
     * 호출한 쪽이 내일 다시 시도하면 되는 상황이므로 서비스가 정한 안내 문구를 그대로 내보낸다.
     * 키 발급은 API 경로에서만 일어나므로 JSON으로만 응답한다.
     * </p>
     *
     * @param e 발생한 예외
     * @return 429 JSON 응답
     */
    @ExceptionHandler(KeyIssueLimitExceededException.class)
    public ResponseEntity<ErrorResponseDTO> handleKeyIssueLimit(KeyIssueLimitExceededException e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body(ErrorResponseDTO.of(HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase(), e.getMessage()));
    }

    /**
     * 경로 변수/파라미터의 타입이 맞지 않는 경우를 처리한다. (400)
     * <p>
     * 예: {@code /read/창세기/abc}처럼 장 번호 자리에 숫자가 아닌 값이 들어온 경우.
     * 클라이언트 요청 형식 오류이므로 {@code warn} 레벨로 기록하고, 서버 오류(500)가 아닌
     * 잘못된 요청(400)으로 정확히 응답한다.
     * API 경로: JSON 에러 응답 반환
     * 그 외 경로: 에러 페이지 렌더링
     * </p>
     *
     * @param request HTTP 요청 객체
     * @param e       발생한 예외
     * @param model   에러 정보를 뷰에 전달하기 위한 모델
     * @return API 요청 시 JSON 응답, 그 외 에러 뷰 이름
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public Object handleTypeMismatch(HttpServletRequest request, MethodArgumentTypeMismatchException e, Model model) {
        log.warn("[400] 잘못된 요청 파라미터 - ip={} uri={} 파라미터명={}", ClientIpResolver.resolve(request), LogSanitizer.sanitize(request.getRequestURI()), e.getName());
        if (isApiRequest(request)) {
            String guide = "chapter".equals(e.getName())
                    ? "요청하신 주소의 형식이 올바르지 않습니다. 장 번호 자리에는 숫자를 넣으세요."
                    : "'" + e.getName() + "' 값의 형식이 올바르지 않습니다. 숫자를 넣으세요.";
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ErrorResponseDTO.of(HttpStatus.BAD_REQUEST.getReasonPhrase(), guide));
        }
        model.addAttribute("status", 400);
        model.addAttribute("title", "잘못된 요청입니다");
        model.addAttribute("message", "요청하신 주소의 형식이 올바르지 않습니다.");
        return "error/error";
    }

    /**
     * 필수 값 누락, 지원하지 않는 요청 방식이나 형식처럼 요청 쪽이 잘못된 경우를 처리한다. (400 · 405 · 406 · 415)
     * <p>
     * 따로 받지 않으면 아래의 500 처리에 걸려 서버 오류로 응답하고 스택 트레이스가 error.log에 쌓인다.
     * 상태 코드와 Allow 같은 헤더는 스프링이 예외에 담아 준 값을 그대로 쓴다.
     * </p>
     *
     * @param request  HTTP 요청 객체
     * @param response 웹 페이지 응답의 상태 코드를 정할 객체
     * @param e        발생한 예외
     * @param model    에러 정보를 뷰에 전달하기 위한 모델
     * @return API 요청 시 JSON 응답, 그 외 에러 뷰 이름
     */
    @ExceptionHandler({
            MissingServletRequestParameterException.class,
            HttpRequestMethodNotSupportedException.class,
            HttpMediaTypeNotSupportedException.class,
            HttpMediaTypeNotAcceptableException.class
    })
    public Object handleRequestFormat(HttpServletRequest request, HttpServletResponse response, Exception e, Model model) {
        ErrorResponse detail = (ErrorResponse) e;
        HttpStatus status = HttpStatus.valueOf(detail.getStatusCode().value());
        log.info("[{}] ip={} uri={} 사유={}", status.value(), ClientIpResolver.resolve(request),
                LogSanitizer.sanitize(request.getRequestURI()), e.getClass().getSimpleName());
        if (isApiRequest(request)) {
            return ResponseEntity.status(status)
                    .headers(detail.getHeaders())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(ErrorResponseDTO.of(status.getReasonPhrase(), requestFormatMessage(e)));
        }
        response.setStatus(status.value());
        model.addAttribute("status", status.value());
        model.addAttribute("title", "잘못된 요청입니다");
        model.addAttribute("message", "요청하신 주소의 형식이 올바르지 않습니다.");
        return "error/error";
    }

    /**
     * 요청 형식 오류를 호출한 쪽이 고칠 수 있도록 안내 문구로 바꾼다.
     *
     * @param e 발생한 예외
     * @return 안내 문구
     */
    private String requestFormatMessage(Exception e) {
        if (e instanceof MissingServletRequestParameterException missing) {
            return "필수 값 '" + missing.getParameterName() + "'이(가) 없습니다.";
        }
        if (e instanceof HttpRequestMethodNotSupportedException) {
            return "지원하지 않는 요청 방식입니다. 사용법은 https://logos-api.com/docs 에 있습니다.";
        }
        return "요청 형식을 처리할 수 없습니다. 응답은 JSON으로만 드립니다.";
    }

    /**
     * 처리되지 않은 모든 예외를 처리한다. (500)
     * <p>
     * 예상치 못한 서버 오류이므로 {@code error} 레벨로 스택 트레이스와 함께 기록한다.
     * API 경로: JSON 에러 응답 반환
     * 그 외 경로: 에러 페이지 렌더링
     * </p>
     *
     * @param request HTTP 요청 객체
     * @param ex      발생한 예외
     * @param model   에러 정보를 뷰에 전달하기 위한 모델
     * @return API 요청 시 JSON 응답, 그 외 에러 뷰 이름
     */
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    @ExceptionHandler(Exception.class)
    public Object handleUnexpected(HttpServletRequest request, Exception ex, Model model) {
        log.error("[500] Unexpected error. ip={} uri={}", ClientIpResolver.resolve(request), LogSanitizer.sanitize(request.getRequestURI()), ex);
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ErrorResponseDTO.of(HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase(),
                            "서버에서 오류가 발생했습니다. 잠시 후 다시 시도해 주세요."));
        }
        model.addAttribute("status", 500);
        model.addAttribute("title", "서버 오류가 발생했습니다");
        model.addAttribute("message", "잠시 후 다시 시도해 주세요.");
        return "error/error";
    }
}