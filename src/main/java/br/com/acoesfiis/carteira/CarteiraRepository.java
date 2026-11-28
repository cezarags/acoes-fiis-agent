package br.com.acoesfiis.carteira;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

interface CarteiraRepository extends JpaRepository<Carteira, Long> {

    /**
     * {@code @EntityGraph} carrega a carteira e as posições em uma consulta só (JOIN).
     * Sem isso, a carteira viria primeiro e as posições em uma segunda consulta quando
     * a lista fosse acessada (carregamento LAZY).
     */
    @EntityGraph(attributePaths = "posicoes")
    Optional<Carteira> findWithPosicoesById(Long id);

    boolean existsByNome(String nome);

    List<Carteira> findAllByOrderByNomeAsc();
}
