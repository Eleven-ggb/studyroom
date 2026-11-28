package com.eleven.studyroom.exception;

import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.Result;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

/**
 * 全局异常处理器 —— 把各类异常严格映射为「HTTP 状态码 + 统一响应体」，是整个后端契约的收口点。
 *
 * <p><b>映射规则（严格对齐接口文档 2.3）：</b></p>
 * <table border="1">
 *   <tr><th>异常</th><th>HTTP</th><th>code</th><th>说明</th></tr>
 *   <tr><td>BusinessException</td><td>由异常自带（默认 200）</td><td>异常自带</td><td>业务失败 200+code；403 类由抛出方指定</td></tr>
 *   <tr><td>参数校验 / 类型 / 报文解析失败</td><td>400</td><td>0</td><td>参数校验类错误不占用业务码</td></tr>
 *   <tr><td>AuthenticationException</td><td>401</td><td>0</td><td>未认证</td></tr>
 *   <tr><td>AccessDeniedException</td><td>403</td><td>0</td><td>越权；封禁/停用/强改密走 BusinessException 带业务码</td></tr>
 *   <tr><td>NoHandlerFoundException / NoResourceFoundException</td><td>404</td><td>0</td><td><b>仅</b>路由不存在才 404</td></tr>
 *   <tr><td>其它未捕获异常</td><td>500</td><td>0</td><td>不向前端泄漏堆栈/SQL</td></tr>
 * </table>
 *
 * <p><b>关键分界：</b>路径匹配成功但记录查不到（如 2003/3001/4001）必须由 Service 抛
 * {@link BusinessException}，走 200 + 业务码，<b>绝不能</b>返回 404 —— 404 只表示路由不存在。</p>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // ==================== 业务异常 ====================

    /**
     * 业务异常：HTTP 状态取异常自带值（默认 200），响应体的 code 为业务码。
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> handleBusinessException(BusinessException ex, HttpServletRequest request) {
        // 403/401 属于鉴权类失败，值得 warn 级留痕；200 的业务失败是常态，debug 即可
        if (ex.getHttpStatus().is4xxClientError()) {
            log.warn("[业务异常] {} {} -> HTTP {} code={} msg={}",
                    request.getMethod(), request.getRequestURI(), ex.getHttpStatus().value(), ex.getCode(), ex.getMessage());
        } else {
            log.debug("[业务失败] {} {} -> code={} msg={}",
                    request.getMethod(), request.getRequestURI(), ex.getCode(), ex.getMessage());
        }
        return build(ex.getHttpStatus(), ex.getCode(), ex.getMessage());
    }

    // ==================== 400 参数错误 ====================

    /**
     * {@code @RequestBody + @Valid} 校验失败（JSON 请求体）。
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Void>> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                     HttpServletRequest request) {
        String msg = ex.getBindingResult().getAllErrors().stream()
                .map(GlobalExceptionHandler::resolveMessage)
                .distinct()
                .collect(Collectors.joining("；"));
        log.debug("[参数校验失败] {} {} -> {}", request.getMethod(), request.getRequestURI(), msg);
        return badRequest(msg);
    }

    /**
     * 表单/查询参数绑定校验失败（非 @RequestBody）。
     */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<Result<Void>> handleBindException(BindException ex, HttpServletRequest request) {
        String msg = ex.getBindingResult().getAllErrors().stream()
                .map(GlobalExceptionHandler::resolveMessage)
                .distinct()
                .collect(Collectors.joining("；"));
        log.debug("[参数绑定失败] {} {} -> {}", request.getMethod(), request.getRequestURI(), msg);
        return badRequest(msg);
    }

    /**
     * 方法参数上的约束校验失败（{@code @Validated} + {@code @Min} 等直接标注在 Controller 方法参数上）。
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Result<Void>> handleConstraintViolation(ConstraintViolationException ex,
                                                                  HttpServletRequest request) {
        String msg = ex.getConstraintViolations().stream()
                .map(ConstraintViolation::getMessage)
                .distinct()
                .collect(Collectors.joining("；"));
        log.debug("[约束校验失败] {} {} -> {}", request.getMethod(), request.getRequestURI(), msg);
        return badRequest(msg);
    }

    /** 缺少必填的 query/form 参数 */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Result<Void>> handleMissingParam(MissingServletRequestParameterException ex) {
        return badRequest("缺少必填参数：" + ex.getParameterName());
    }

    /** 缺少必填的请求头等绑定错误 */
    @ExceptionHandler(ServletRequestBindingException.class)
    public ResponseEntity<Result<Void>> handleServletRequestBinding(ServletRequestBindingException ex) {
        return badRequest("请求参数不完整");
    }

    /** 参数类型不匹配，如 page=abc、seatId=中文 */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Result<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return badRequest("参数格式错误：" + ex.getName());
    }

    /**
     * 请求体无法解析：非法 JSON、字段类型对不上、body 为空。
     * 注意不要回传原始异常信息（会暴露内部类名），前端只需要知道「格式不对」。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Result<Void>> handleNotReadable(HttpMessageNotReadableException ex,
                                                          HttpServletRequest request) {
        log.debug("[请求体解析失败] {} {} -> {}", request.getMethod(), request.getRequestURI(), ex.getMessage());
        return badRequest("请求体格式错误");
    }

    /** 上传文件超过大小限制（契约：图片大小超限 → 400） */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Result<Void>> handleMaxUploadSize(MaxUploadSizeExceededException ex) {
        return badRequest("上传文件超出大小限制");
    }

    /**
     * 请求的 Content-Type 不被接口接受（如上传接口声明了 {@code consumes=multipart/form-data}，
     * 客户端却用 {@code application/json} 调）。
     *
     * <p><b>为什么映射成 400 而不是 415：</b>契约把「上传参数不对」统一收口为
     * 400 + code=0（与缺少 file 字段、超大文件一致），前端只需判断一种失败分支；
     * 若返回 415，Swagger/Apifox 里手滑选错 body 类型时看到的错误形态会和其他非法上传不一致。
     * 不处理的话会落到兜底 {@code Exception} → 500，把「传参错误」误报成「服务异常」。</p>
     */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Result<Void>> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex,
                                                                    HttpServletRequest request) {
        log.debug("[Content-Type 不支持] {} {} -> {}", request.getMethod(), request.getRequestURI(),
                ex.getContentType());
        return badRequest("请求的 Content-Type 不支持，请使用 multipart/form-data");
    }

    /**
     * multipart 请求里缺少指定的文件 part（如表单字段名不是 {@code file}）。
     * 不单独处理会落到兜底 500，前端看到「服务异常」而非「参数不对」。
     */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<Result<Void>> handleMissingPart(MissingServletRequestPartException ex) {
        return badRequest("缺少必填文件：" + ex.getRequestPartName());
    }

    /**
     * 请求不是合法的 multipart（如没设 boundary、body 为空）。
     * 注意 {@link MaxUploadSizeExceededException} 是它的子类，已被更精确的处理器接走。
     */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Result<Void>> handleMultipart(MultipartException ex) {
        return badRequest("上传请求格式错误，请使用 multipart/form-data");
    }

    // ==================== 401 / 403 / 404 / 405 ====================

    /**
     * 未认证：token 缺失/无效/过期。
     * 过滤器链内抛出的认证异常不会进到这里（见 SecurityConfig 的 AuthenticationEntryPoint），
     * 此处理器兜住 Controller/Service 层主动抛出的场景。
     */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Result<Void>> handleAuthentication(AuthenticationException ex) {
        log.warn("[未认证] {}", ex.getMessage());
        return build(HttpStatus.UNAUTHORIZED, BizCode.FAIL.getCode(), "登录状态已失效，请重新登录");
    }

    /**
     * 越权访问（Spring Security 抛出）。code=0。
     * 封禁(1003)/停用(1005)/强改密(1006) 不走这里 —— 那三种要带专属业务码，由业务层抛 BusinessException。
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Result<Void>> handleAccessDenied(AccessDeniedException ex) {
        log.warn("[越权访问] {}", ex.getMessage());
        return build(HttpStatus.FORBIDDEN, BizCode.FAIL.getCode(), "无权限访问");
    }

    /** 路由不存在（DispatcherServlet 未找到 handler）→ 404 */
    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<Result<Void>> handleNoHandlerFound(NoHandlerFoundException ex) {
        log.debug("[路由不存在] {} {}", ex.getHttpMethod(), ex.getRequestURL());
        return build(HttpStatus.NOT_FOUND, BizCode.FAIL.getCode(), "请求路径不存在");
    }

    /** 静态资源/路径不存在（Spring 6.1+ 由 ResourceHttpRequestHandler 抛出）→ 404 */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Result<Void>> handleNoResourceFound(NoResourceFoundException ex) {
        log.debug("[路径不存在] {}", ex.getResourcePath());
        return build(HttpStatus.NOT_FOUND, BizCode.FAIL.getCode(), "请求路径不存在");
    }

    /** 请求方法不支持（如用 GET 调 POST 接口） */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Result<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        return build(HttpStatus.METHOD_NOT_ALLOWED, BizCode.FAIL.getCode(),
                "不支持的请求方法：" + ex.getMethod());
    }

    // ==================== 500 ====================

    /**
     * 唯一键/外键等数据完整性冲突。
     * <b>注意：</b>注册 1001、预约 2001/2004 这类可预见冲突必须在业务层就地捕获并转换为业务码，
     * 落在这里说明是没被识别的约束，按 500 处理并打 error 日志（含 SQL 摘要，便于定位）。
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Result<Void>> handleDuplicateKey(DuplicateKeyException ex, HttpServletRequest request) {
        log.error("[唯一键冲突未映射] {} {}", request.getMethod(), request.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, BizCode.FAIL.getCode(), "数据已存在，请检查后重试");
    }

    /** 其它数据完整性异常（约束、截断、非法值等） */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Result<Void>> handleDataIntegrity(DataIntegrityViolationException ex,
                                                            HttpServletRequest request) {
        log.error("[数据完整性异常] {} {}", request.getMethod(), request.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, BizCode.FAIL.getCode(), "数据处理失败，请稍后重试");
    }

    /** 兜底：任何未预料异常 → 500，绝不把堆栈透给前端 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("[未捕获异常] {} {}", request.getMethod(), request.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, BizCode.FAIL.getCode(), "服务异常，请稍后重试");
    }

    // ==================== 内部工具 ====================

    /** 400 + code=0 */
    private static ResponseEntity<Result<Void>> badRequest(String msg) {
        return build(HttpStatus.BAD_REQUEST, BizCode.FAIL.getCode(), msg);
    }

    private static ResponseEntity<Result<Void>> build(HttpStatus status, int code, String msg) {
        return ResponseEntity.status(status).body(Result.error(code, msg));
    }

    /** 取校验提示：优先 field + 默认文案，避免只看到 "不能为空" 不知道是哪个字段 */
    private static String resolveMessage(ObjectError error) {
        String defaultMessage = error.getDefaultMessage();
        if (error instanceof FieldError fieldError) {
            return defaultMessage != null ? defaultMessage : fieldError.getField() + " 参数不合法";
        }
        return defaultMessage != null ? defaultMessage : "参数不合法";
    }
}
