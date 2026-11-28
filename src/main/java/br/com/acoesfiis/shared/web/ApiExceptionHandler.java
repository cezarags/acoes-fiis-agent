package br.com.acoesfiis.shared.web;

import br.com.acoesfiis.shared.exception.ConflitoException;
import br.com.acoesfiis.shared.exception.DadoInvalidoException;
import br.com.acoesfiis.shared.exception.RecursoNaoEncontradoException;
import br.com.acoesfiis.shared.exception.RegraDeNegocioException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Traduz exceções em respostas HTTP no formato <b>Problem Details</b> (RFC 9457).
 *
 * <p>Ter um único ponto de tradução mantém os controllers limpos (eles não têm
 * try/catch) e garante que todo erro da API tenha o mesmo formato JSON.
 *
 * <p>Estender {@link ResponseEntityExceptionHandler} faz os erros que o próprio Spring
 * MVC gera (JSON malformado, método não suportado...) também saírem como Problem Details.
 */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    ProblemDetail naoEncontrado(RecursoNaoEncontradoException ex) {
        return problema(HttpStatus.NOT_FOUND, "Recurso não encontrado", ex.getMessage());
    }

    @ExceptionHandler(ConflitoException.class)
    ProblemDetail conflito(ConflitoException ex) {
        return problema(HttpStatus.CONFLICT, "Conflito", ex.getMessage());
    }

    @ExceptionHandler(RegraDeNegocioException.class)
    ProblemDetail regraDeNegocio(RegraDeNegocioException ex) {
        return problema(HttpStatus.UNPROCESSABLE_ENTITY, "Regra de negócio violada", ex.getMessage());
    }

    @ExceptionHandler(DadoInvalidoException.class)
    ProblemDetail dadoInvalido(DadoInvalidoException ex) {
        return problema(HttpStatus.BAD_REQUEST, "Dado inválido", ex.getMessage());
    }

    /**
     * Rede de segurança: a aplicação verifica duplicidade antes de gravar, mas duas
     * requisições simultâneas podem passar pela verificação ao mesmo tempo. Quem
     * desempata é a constraint UNIQUE do banco.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail violacaoDeIntegridade(DataIntegrityViolationException ex) {
        // O detalhe técnico vai para o log, não para o cliente (pode expor o schema).
        log.warn("Violação de integridade no banco", ex);
        return problema(HttpStatus.CONFLICT, "Conflito", "A operação viola uma restrição de integridade dos dados.");
    }

    /** Outra requisição alterou o mesmo registro entre a leitura e a escrita (@Version). */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail edicaoConcorrente(ObjectOptimisticLockingFailureException ex) {
        return problema(HttpStatus.CONFLICT, "Edição concorrente",
            "O recurso foi alterado por outra requisição. Tente novamente.");
    }

    /** Erros de Bean Validation no corpo da requisição: devolve a lista de campos inválidos. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> erros = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
            .forEach(erro -> erros.putIfAbsent(erro.getField(), erro.getDefaultMessage()));

        ProblemDetail problema = problema(HttpStatus.BAD_REQUEST, "Dados inválidos",
            "Um ou mais campos não passaram na validação.");
        problema.setProperty("campos", erros);
        return ResponseEntity.badRequest().body(problema);
    }

    private static ProblemDetail problema(HttpStatus status, String titulo, String detalhe) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(status, detalhe);
        problema.setTitle(titulo);
        return problema;
    }
}
