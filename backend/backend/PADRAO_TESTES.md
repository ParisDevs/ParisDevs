# PADRAO_TESTES.md - Padrão Técnico de Testes Unitários (Backend ParisDevs)

Este documento estabelece o padrão oficial para concepção, escrita, organização e execução de testes unitários no backend do projeto **ParisDevs** (Spring Boot 4.1.1, Java 21).

---

## 1. Stack e Bibliotecas Oficiais
Os testes unitários devem utilizar exclusivamente as bibliotecas já disponíveis no ecossistema do projeto (definidas no `pom.xml`):
- **JUnit 5** (`org.junit.jupiter.api.*`) para estruturação e execução dos testes.
- **Mockito** (`org.mockito.*`) para simulação de dependências e comportamentos (`@Mock`, `@InjectMocks`, `when`, `verify`).
- **Spring Boot Test** (`spring-boot-starter-data-jpa-test`, `spring-boot-starter-webmvc-test`) apenas quando necessário para testes de contexto integrado ou camadas web.

---

## 2. Organização e Nomenclatura
- **Localização**: Os testes unitários devem residir em `backend/src/test/java/com/parisdevs/api/`, espelhando o pacote da classe testada (ex: classes em `com.parisdevs.api.service` devem ser testadas em `com.parisdevs.api.service`).
- **Nomenclatura de Classes**: A classe de teste deve possuir o sufixo `Test` (ex: `UsuarioService` → `UsuarioServiceTest`).
- **Nomenclatura de Métodos**: Utilize nomes descritivos em camelCase ou snake_case legível que expressem o comportamento esperado e o cenário testado (ex: `deveRetornarUsuarioQuandoIdExistir`, `lancarExcecaoQuandoCpfDuplicado`).

---

## 3. Padrão Estrutural: AAA (Arrange, Act, Assert)
Todo método de teste deve seguir claramente o padrão **AAA**:
1. **Arrange (Preparação)**: Instanciação de objetos, mocks de repositórios/serviços e configuração de stubs (`when(...).thenReturn(...)`).
2. **Act (Ação)**: Execução do método sob teste da classe de serviço.
3. **Assert (Asserção)**: Validação do resultado obtido e verificação de interações com dependências (`verify`).

---

## 4. Uso de Mockito e Injeção de Dependências
Para testes unitários puros de Services:
- Anote a classe de teste com `@ExtendWith(MockitoExtension.class)` quando aplicável.
- Utilize `@Mock` para simular os repositórios (`JpaRepository`) ou serviços colaborativos.
- Utilize `@InjectMocks` na instância da Service que está sendo testada.
- Evite carregar o contexto completo do Spring (`@SpringBootTest`) em testes puramente unitários de regras de negócio em Services, garantindo alta velocidade de execução.

---

## 5. Testes Parametrizados (`@ParameterizedTest`)
Sempre que múltiplos conjuntos de dados testarem a mesma regra com variações de entrada e saída, utilize testes parametrizados para evitar duplicação de código:
- `@ParameterizedTest`
- `@CsvSource` para valores primitivos tabulares simples.
- `@MethodSource` para objetos complexos ou cenários estruturados.

---

## 6. Tratamento de Exceções e Assertions
- Utilize `org.junit.jupiter.api.Assertions.*` para asserções claras (`assertEquals`, `assertTrue`, `assertFalse`, `assertNotNull`, `assertNull`).
- Para validação de exceções de negócio lançadas pelas services, utilize `assertThrows`:
  ```java
  ExcecaoNegocio ex = assertThrows(ExcecaoNegocio.class, () -> {
      service.metodoQueFalha();
  });
  assertEquals("Mensagem esperada", ex.getMessage());
  ```

---

## 7. Verificação de Interações (`verify`)
Em métodos que realizam operações de escrita (`save`, `delete`, envios de notificação), utilize o `verify` do Mockito para garantir que as interações com os repositórios ou dependências ocorreram exatamente no número esperado de vezes:
```java
verify(repository, times(1)).save(any(Entidade.class));
```

---

## 8. Cenários Obrigatórios por Service
Cada suíte de testes de Service deve cobrir obrigatoriamente:
1. **Cenário Positivo (Happy Path)**: Comportamento esperado com parâmetros válidos e dados existentes.
2. **Cenários Negativos / Exceções**: Tentativa de acesso a recursos inexistentes, violação de regras de negócio ou validações inválidas.
3. **Condições de Contorno (Edge Cases)**: Valores nulos, listas vazias, limites numéricos ou regras específicas de domínio (como validações de transferência interna e DRE).

---

## 9. Diretrizes Técnicas Complementares (Boas Práticas de Engenharia)

- **Isolamento Absoluto**: Os testes unitários devem funcionar de forma totalmente isolada, sem depender de banco de dados real, APIs externas, sistemas de arquivos ou serviços de rede. Toda colaboração externa deve ser devidamente mockada.
- **Foco no Comportamento**: Teste comportamentos observáveis, resultados retornados, exceções lançadas e regras de negócio aplicadas. Evite testar detalhes internos de implementação ou chamar métodos privados diretamente (`private`).
- **Cobertura Abrangente de Caminhos**: Analise minuciosamente condicionais (`if/else`, operador ternário), ramificações lógicas, validações e diferentes fluxos de execução do método.
- **Uso Consciente de Mocks**: Utilize o `verify` apenas quando a interação com uma dependência (como um comando de gravação ou chamada de API colaborativa) for relevante para o contrato esperado. Evite verificações excessivas ou redundantes que engessam a refatoração.
- **Proteção do Código de Produção**: **Nunca** modifique classes de produção com o único propósito de facilitar a escrita de testes (ex: alterar visibilidade de `private` para `package-private` ou `public` sem necessidade de negócio). Caso exista alguma limitação arquitetural intransponível, documente o problema e apresente alternativas.
- **Independência dos Testes**: Cada método de teste deve ser estritamente independente. Nenhuma asserção ou estado pode depender da ordem de execução ou de efeitos colaterais deixados por outro teste da suíte.

---

## 10. Execução e Validação via Maven
Os testes devem ser executados e validados via linha de comando no diretório `backend`:
- Executar todos os testes:
  ```bash
  mvnw.cmd test  # No Windows
  # ou ./mvnw test
  ```
- O build completo (compilação + testes) deve passar sem falhas (`BUILD SUCCESS`).

---

## 11. Critérios de Qualidade e Cobertura
- Cobertura direcionada às regras de negócio críticas do domínio financeiro e DRE.
- Ausência de dependência de banco de dados externo em testes unitários puros (isolamento via Mockito).
- Legibilidade e clareza nos nomes e na estrutura dos testes.
- Toda nova Service desenvolvida deve vir acompanhada de sua respectiva suíte de testes unitários seguindo este padrão.
