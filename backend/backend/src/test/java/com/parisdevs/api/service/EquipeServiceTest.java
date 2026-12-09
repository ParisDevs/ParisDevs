
package com.parisdevs.api.service;

import com.parisdevs.api.dto.*;
import com.parisdevs.api.entity.*;
import com.parisdevs.api.enums.TipoConversa;
import com.parisdevs.api.exception.AcessoNegadoException;
import com.parisdevs.api.exception.EquipeDadosInvalidosException;
import com.parisdevs.api.exception.EquipeNaoEncontradoException;
import com.parisdevs.api.exception.UsuarioNaoEncontradoException;
import com.parisdevs.api.repository.ConversaRepository;
import com.parisdevs.api.repository.EventoPessoalRepository;
import com.parisdevs.api.repository.ItemChecklistRepository;
import com.parisdevs.api.repository.MembroConversaRepository;
import com.parisdevs.api.repository.MensagemRepository;
import com.parisdevs.api.repository.UsuarioRepository;
import com.parisdevs.api.enums.Cargo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.mockito.ArgumentMatchers.eq;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EquipeServiceTest {

    @Mock
    private AuthUsuario auth;

    @Mock
    private ConversaRepository conversas;

    @Mock
    private MembroConversaRepository membros;

    @Mock
    private MensagemRepository mensagens;

    @Mock
    private EventoPessoalRepository eventos;

    @Mock
    private ItemChecklistRepository checklist;

    @Mock
    private UsuarioRepository usuarios;

    @InjectMocks
    private EquipeService equipeService;

    private Usuario usuario;

    @BeforeEach
    void configurar() {
        usuario = new Usuario();
        usuario.setId(1);

        when(auth.obrigatorio()).thenReturn(usuario);
    }

    @Test
    void deveCriarPrimeiroItemComOrdemUm() {
        // Arrange
        when(checklist.findByUsuarioOrderByOrdemAscIdAsc(usuario))
                .thenReturn(List.of());

        when(checklist.save(any(ItemChecklist.class)))
                .thenAnswer(invocacao -> {
                    ItemChecklist item = invocacao.getArgument(0);
                    item.setId(1L);
                    return item;
                });

        // Act
        var resultado = equipeService.criarItem(" Comprar material ");

        // Assert
        assertNotNull(resultado);
        assertEquals(1L, resultado.id());
        assertEquals("Comprar material", resultado.texto());
        assertEquals(1, resultado.ordem());
        assertFalse(resultado.feito());

        verify(checklist).save(any(ItemChecklist.class));
    }

    @Test
    void deveCriarItemComOrdemSeguinteAoUltimo() {
        // Arrange
        ItemChecklist existente = new ItemChecklist();
        existente.setOrdem(3);

        when(checklist.findByUsuarioOrderByOrdemAscIdAsc(usuario))
                .thenReturn(List.of(existente));

        when(checklist.save(any(ItemChecklist.class)))
                .thenAnswer(invocacao -> {
                    ItemChecklist item = invocacao.getArgument(0);
                    item.setId(2L);
                    return item;
                });

        // Act
        var resultado = equipeService.criarItem("Revisar relatório");

        // Assert
        assertNotNull(resultado);
        assertEquals(4, resultado.ordem());
        assertEquals("Revisar relatório", resultado.texto());

        verify(checklist).save(any(ItemChecklist.class));
    }

    @Test
    void deveRejeitarCriacaoDeItemComTextoVazio() {
        // Arrange
        when(checklist.findByUsuarioOrderByOrdemAscIdAsc(usuario))
                .thenReturn(List.of());

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.criarItem("   ")
        );

        verify(checklist, never()).save(any(ItemChecklist.class));
    }


    @Test
    void deveRejeitarCriacaoDeItemComTextoAcimaDeDuzentosCaracteres() {
        // Arrange
        when(checklist.findByUsuarioOrderByOrdemAscIdAsc(usuario))
                .thenReturn(List.of());

        String texto = "A".repeat(201);

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.criarItem(texto)
        );

        verify(checklist, never()).save(any(ItemChecklist.class));
    }

    @Test
    void deveListarItensDoChecklistDoUsuario() {
        // Arrange
        ItemChecklist primeiro = new ItemChecklist();
        primeiro.setId(1L);
        primeiro.setUsuario(usuario);
        primeiro.setTexto("Estudar Java");
        primeiro.setFeito(false);
        primeiro.setOrdem(1);

        ItemChecklist segundo = new ItemChecklist();
        segundo.setId(2L);
        segundo.setUsuario(usuario);
        segundo.setTexto("Revisar testes");
        segundo.setFeito(true);
        segundo.setOrdem(2);

        when(checklist.findByUsuarioOrderByOrdemAscIdAsc(usuario))
                .thenReturn(List.of(primeiro, segundo));

        // Act
        var resultado = equipeService.listarChecklist();

        // Assert
        assertEquals(2, resultado.size());

        assertEquals("Estudar Java", resultado.get(0).texto());
        assertFalse(resultado.get(0).feito());
        assertEquals(1, resultado.get(0).ordem());

        assertEquals("Revisar testes", resultado.get(1).texto());
        assertTrue(resultado.get(1).feito());
        assertEquals(2, resultado.get(1).ordem());

        verify(checklist).findByUsuarioOrderByOrdemAscIdAsc(usuario);
    }

    @Test
    void deveRetornarListaVaziaQuandoNaoExistiremItensNoChecklist() {
        // Arrange
        when(checklist.findByUsuarioOrderByOrdemAscIdAsc(usuario))
                .thenReturn(List.of());

        // Act
        var resultado = equipeService.listarChecklist();

        // Assert
        assertNotNull(resultado);
        assertTrue(resultado.isEmpty());

        verify(checklist).findByUsuarioOrderByOrdemAscIdAsc(usuario);
    }


    @Test
    void deveAtualizarTodosOsCamposDoItem() {
        // Arrange
        ItemChecklist item = new ItemChecklist();
        item.setId(1L);
        item.setUsuario(usuario);
        item.setTexto("Estudar Java");
        item.setFeito(false);
        item.setOrdem(1);

        when(checklist.findById(1L)).thenReturn(java.util.Optional.of(item));

        var dto = new ItemChecklistPatchDto("Estudar Spring", true, 3);

        // Act
        var resultado = equipeService.atualizarItem(1L, dto);

        // Assert
        assertEquals("Estudar Spring", resultado.texto());
        assertTrue(resultado.feito());
        assertEquals(3, resultado.ordem());

        assertEquals("Estudar Spring", item.getTexto());
        assertTrue(item.isFeito());
        assertEquals(3, item.getOrdem());
    }

    @Test
    void deveManterItemSemAlteracoesQuandoDtoForNulo() {
        // Arrange
        ItemChecklist item = new ItemChecklist();
        item.setId(1L);
        item.setUsuario(usuario);
        item.setTexto("Estudar Java");
        item.setFeito(false);
        item.setOrdem(2);

        when(checklist.findById(1L)).thenReturn(java.util.Optional.of(item));

        // Act
        var resultado = equipeService.atualizarItem(1L, null);

        // Assert
        assertEquals("Estudar Java", resultado.texto());
        assertFalse(resultado.feito());
        assertEquals(2, resultado.ordem());
    }

    @Test
    void deveImpedirAtualizacaoDeItemDeOutroUsuario() {
        // Arrange
        Usuario outroUsuario = new Usuario();
        outroUsuario.setId(2);

        ItemChecklist item = new ItemChecklist();
        item.setId(1L);
        item.setUsuario(outroUsuario);
        item.setTexto("Item de outro usuário");

        when(checklist.findById(1L)).thenReturn(java.util.Optional.of(item));

        var dto = new ItemChecklistPatchDto("Alteração indevida", true, 2);

        // Act
        // Assert
        assertThrows(
                AcessoNegadoException.class,
                () -> equipeService.atualizarItem(1L, dto)
        );

        assertEquals("Item de outro usuário", item.getTexto());
    }

    @Test
    void deveRemoverItemDoProprioUsuario() {
        // Arrange
        ItemChecklist item = new ItemChecklist();
        item.setId(1L);
        item.setUsuario(usuario);
        item.setTexto("Item para remover");

        when(checklist.findById(1L)).thenReturn(java.util.Optional.of(item));

        // Act
        equipeService.removerItem(1L);

        // Assert
        verify(checklist).delete(item);
    }


    @Test
    void deveListarEventosDoPeriodoInformado() {
        // Arrange
        int ano = 2026;
        int mes = 12;

        when(eventos.findByUsuarioAndDataBetweenOrderByDataAscHoraInicioAsc(
                eq(usuario),
                eq(LocalDate.of(2026, 12, 1)),
                eq(LocalDate.of(2026, 12, 31))
        )).thenReturn(List.of());

        // Act
        var resultado = equipeService.listarEventos(ano, mes);

        // Assert
        assertNotNull(resultado);
        assertTrue(resultado.isEmpty());

        verify(eventos).findByUsuarioAndDataBetweenOrderByDataAscHoraInicioAsc(
                usuario,
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 31)
        );
    }

    @Test
    void deveCriarEventoComDadosValidos() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 12, 10);

        var dto = new EventoPessoalRequestDto(
                "Reunião da equipe",
                data,
                "14:30",
                "Alinhamento do projeto",
                null
        );

        when(eventos.save(any(EventoPessoal.class)))
                .thenAnswer(invocacao -> {
                    EventoPessoal evento = invocacao.getArgument(0);
                    evento.setId(1L);
                    return evento;
                });

        // Act
        var resultado = equipeService.criarEvento(dto);

        // Assert
        assertNotNull(resultado);
        assertEquals(1L, resultado.id());
        assertEquals("Reunião da equipe", resultado.titulo());
        assertEquals(data, resultado.data());
        assertEquals(LocalTime.of(14, 30), resultado.horaInicio());
        assertEquals("Alinhamento do projeto", resultado.notas());
        assertFalse(resultado.feito());

        verify(eventos).save(any(EventoPessoal.class));
    }

    @Test
    void deveRejeitarCriacaoDeEventoSemData() {
        // Arrange
        var dto = new EventoPessoalRequestDto(
                "Reunião da equipe",
                null,
                "14:30",
                null,
                null
        );

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.criarEvento(dto)
        );

        verify(eventos, never()).save(any(EventoPessoal.class));
    }


    @Test
    void deveRejeitarCriacaoDeEventoComTituloVazio() {
        // Arrange
        var dto = new EventoPessoalRequestDto(
                "   ",
                LocalDate.of(2026, 12, 10),
                "14:30",
                null,
                null
        );

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.criarEvento(dto)
        );

        verify(eventos, never()).save(any(EventoPessoal.class));
    }

    @Test
    void deveRejeitarCriacaoDeEventoComTituloAcimaDeCentoEVinteCaracteres() {
        // Arrange
        var dto = new EventoPessoalRequestDto(
                "A".repeat(121),
                LocalDate.of(2026, 12, 10),
                "14:30",
                null,
                null
        );

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.criarEvento(dto)
        );

        verify(eventos, never()).save(any(EventoPessoal.class));
    }

    @Test
    void deveRejeitarCriacaoDeEventoComHorarioInvalido() {
        // Arrange
        var dto = new EventoPessoalRequestDto(
                "Reunião",
                LocalDate.of(2026, 12, 10),
                "25:90",
                null,
                null
        );

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.criarEvento(dto)
        );

        verify(eventos, never()).save(any(EventoPessoal.class));
    }

    @Test
    void deveRejeitarCriacaoDeEventoComNotasAcimaDeQuatrocentosCaracteres() {
        // Arrange
        var dto = new EventoPessoalRequestDto(
                "Reunião",
                LocalDate.of(2026, 12, 10),
                "14:30",
                "A".repeat(401),
                null
        );

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.criarEvento(dto)
        );

        verify(eventos, never()).save(any(EventoPessoal.class));
    }


    @Test
    void deveAtualizarTodosOsCamposDoEvento() {
        // Arrange
        EventoPessoal evento = new EventoPessoal();
        evento.setId(1L);
        evento.setUsuario(usuario);
        evento.setTitulo("Reunião antiga");
        evento.setData(LocalDate.of(2026, 12, 10));
        evento.setHoraInicio(LocalTime.of(10, 0));
        evento.setNotas("Notas antigas");
        evento.setFeito(false);

        when(eventos.findById(1L))
                .thenReturn(java.util.Optional.of(evento));

        var dto = new EventoPessoalRequestDto(
                "Reunião atualizada",
                LocalDate.of(2026, 12, 15),
                "14:30",
                "Novas notas",
                true
        );

        // Act
        var resultado = equipeService.atualizarEvento(1L, dto);

        // Assert
        assertEquals("Reunião atualizada", resultado.titulo());
        assertEquals(LocalDate.of(2026, 12, 15), resultado.data());
        assertEquals(LocalTime.of(14, 30), resultado.horaInicio());
        assertEquals("Novas notas", resultado.notas());
        assertTrue(resultado.feito());
    }

    @Test
    void deveManterEventoSemAlteracoesQuandoDtoForNulo() {
        // Arrange
        EventoPessoal evento = new EventoPessoal();
        evento.setId(1L);
        evento.setUsuario(usuario);
        evento.setTitulo("Consulta");
        evento.setData(LocalDate.of(2026, 12, 20));
        evento.setHoraInicio(LocalTime.of(9, 0));
        evento.setNotas("Levar documentos");
        evento.setFeito(false);

        when(eventos.findById(1L))
                .thenReturn(java.util.Optional.of(evento));

        // Act
        var resultado = equipeService.atualizarEvento(1L, null);

        // Assert
        assertEquals("Consulta", resultado.titulo());
        assertEquals(LocalDate.of(2026, 12, 20), resultado.data());
        assertEquals(LocalTime.of(9, 0), resultado.horaInicio());
        assertEquals("Levar documentos", resultado.notas());
        assertFalse(resultado.feito());
    }

    @Test
    void deveImpedirAtualizacaoDeEventoDeOutroUsuario() {
        // Arrange
        Usuario outroUsuario = new Usuario();
        outroUsuario.setId(2);

        EventoPessoal evento = new EventoPessoal();
        evento.setId(1L);
        evento.setUsuario(outroUsuario);
        evento.setTitulo("Evento particular");

        when(eventos.findById(1L))
                .thenReturn(java.util.Optional.of(evento));

        var dto = new EventoPessoalRequestDto(
                "Alteração indevida",
                LocalDate.of(2026, 12, 15),
                null,
                null,
                null
        );

        // Act
        // Assert
        assertThrows(
                AcessoNegadoException.class,
                () -> equipeService.atualizarEvento(1L, dto)
        );

        assertEquals("Evento particular", evento.getTitulo());
    }

    @Test
    void deveRemoverEventoDoProprioUsuario() {
        // Arrange
        EventoPessoal evento = new EventoPessoal();
        evento.setId(1L);
        evento.setUsuario(usuario);
        evento.setTitulo("Evento para remover");

        when(eventos.findById(1L))
                .thenReturn(java.util.Optional.of(evento));

        // Act
        equipeService.removerEvento(1L);

        // Assert
        verify(eventos).delete(evento);
    }


    @Test
    void deveLancarExcecaoAoAtualizarEventoInexistente() {
        // Arrange
        when(eventos.findById(99L))
                .thenReturn(java.util.Optional.empty());

        var dto = new EventoPessoalRequestDto(
                "Novo evento",
                LocalDate.of(2026, 12, 15),
                null,
                null,
                null
        );

        // Act
        // Assert
        assertThrows(
                EquipeNaoEncontradoException.class,
                () -> equipeService.atualizarEvento(99L, dto)
        );
    }

    @Test
    void deveLancarExcecaoAoRemoverEventoInexistente() {
        // Arrange
        when(eventos.findById(99L))
                .thenReturn(java.util.Optional.empty());

        // Act
        // Assert
        assertThrows(
                EquipeNaoEncontradoException.class,
                () -> equipeService.removerEvento(99L)
        );

        verify(eventos, never()).delete(any(EventoPessoal.class));
    }

    @Test
    void deveLimparHorarioAoAtualizarEventoComHorarioEmBranco() {
        // Arrange
        EventoPessoal evento = new EventoPessoal();
        evento.setId(1L);
        evento.setUsuario(usuario);
        evento.setTitulo("Reunião");
        evento.setData(LocalDate.of(2026, 12, 10));
        evento.setHoraInicio(LocalTime.of(14, 30));

        when(eventos.findById(1L))
                .thenReturn(java.util.Optional.of(evento));

        var dto = new EventoPessoalRequestDto(
                null,
                null,
                "   ",
                null,
                null
        );

        // Act
        var resultado = equipeService.atualizarEvento(1L, dto);

        // Assert
        assertNull(resultado.horaInicio());
        assertEquals("Reunião", resultado.titulo());
        assertEquals(LocalDate.of(2026, 12, 10), resultado.data());
    }

    @Test
    void devePreservarCamposNaoInformadosNaAtualizacaoDoEvento() {
        // Arrange
        EventoPessoal evento = new EventoPessoal();
        evento.setId(1L);
        evento.setUsuario(usuario);
        evento.setTitulo("Reunião");
        evento.setData(LocalDate.of(2026, 12, 10));
        evento.setHoraInicio(LocalTime.of(14, 30));
        evento.setNotas("Notas originais");
        evento.setFeito(false);

        when(eventos.findById(1L))
                .thenReturn(java.util.Optional.of(evento));

        var dto = new EventoPessoalRequestDto(
                "Reunião atualizada",
                null,
                null,
                null,
                null
        );

        // Act
        var resultado = equipeService.atualizarEvento(1L, dto);

        // Assert
        assertEquals("Reunião atualizada", resultado.titulo());
        assertEquals(LocalDate.of(2026, 12, 10), resultado.data());
        assertEquals(LocalTime.of(14, 30), resultado.horaInicio());
        assertEquals("Notas originais", resultado.notas());
        assertFalse(resultado.feito());
    }


    @Test
    void deveRejeitarAberturaDeConversaDiretaComUsuarioNulo() {
        // Arrange
        Integer usuarioId = null;

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.abrirDireta(usuarioId)
        );

        verify(usuarios, never()).findById(anyInt());
    }

    @Test
    void deveRejeitarAberturaDeConversaDiretaConsigoMesmo() {
        // Arrange
        Integer usuarioId = usuario.getId();

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.abrirDireta(usuarioId)
        );

        verify(usuarios, never()).findById(anyInt());
    }

    @Test
    void deveLancarExcecaoQuandoUsuarioDaConversaDiretaNaoExistir() {
        // Arrange
        when(usuarios.findById(2))
                .thenReturn(java.util.Optional.empty());

        // Act
        // Assert
        assertThrows(
                UsuarioNaoEncontradoException.class,
                () -> equipeService.abrirDireta(2)
        );

        verify(usuarios).findById(2);
    }

    @Test
    void deveReutilizarConversaDiretaExistente() {
        // Arrange
        Usuario outroUsuario = new Usuario();
        outroUsuario.setId(2);
        outroUsuario.setNome("Maria");

        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.DIRETA);
        conversa.setCriadoPor(usuario);

        when(usuarios.findById(2))
                .thenReturn(java.util.Optional.of(outroUsuario));

        when(conversas.findByChaveDireta("1:2"))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(new MembroConversa()));

        when(membros.findByConversaWithUsuario(conversa))
                .thenReturn(List.of());

        when(mensagens.findTopByConversaOrderByCriadoEmDesc(conversa))
                .thenReturn(java.util.Optional.empty());

        // Act
        var resultado = equipeService.abrirDireta(2);

        // Assert
        assertNotNull(resultado);
        assertEquals(10L, resultado.id());

        verify(conversas, never()).save(any(Conversa.class));
    }


    @Test
    void deveCriarNovaConversaDiretaQuandoNaoExistirUma() {
        // Arrange
        Usuario outroUsuario = new Usuario();
        outroUsuario.setId(2);
        outroUsuario.setNome("Maria");

        when(usuarios.findById(2))
                .thenReturn(java.util.Optional.of(outroUsuario));

        when(conversas.findByChaveDireta("1:2"))
                .thenReturn(java.util.Optional.empty());

        when(conversas.save(any(Conversa.class)))
                .thenAnswer(invocacao -> {
                    Conversa conversa = invocacao.getArgument(0);
                    conversa.setId(20L);
                    return conversa;
                });

        when(membros.findByConversaAndUsuario(any(Conversa.class), eq(usuario)))
                .thenReturn(java.util.Optional.of(new MembroConversa()));

        when(membros.findByConversaWithUsuario(any(Conversa.class)))
                .thenReturn(List.of());

        when(mensagens.findTopByConversaOrderByCriadoEmDesc(any(Conversa.class)))
                .thenReturn(java.util.Optional.empty());

        // Act
        var resultado = equipeService.abrirDireta(2);

        // Assert
        assertNotNull(resultado);
        assertEquals(20L, resultado.id());

        verify(conversas).save(any(Conversa.class));
        verify(membros, times(2)).save(any(MembroConversa.class));
    }

    @Test
    void deveGerarChaveDiretaIndependentementeDaOrdemDosUsuarios() {
        // Arrange
        Usuario outroUsuario = new Usuario();
        outroUsuario.setId(0);
        outroUsuario.setNome("Carlos");

        when(usuarios.findById(0))
                .thenReturn(java.util.Optional.of(outroUsuario));

        when(conversas.findByChaveDireta("0:1"))
                .thenReturn(java.util.Optional.empty());

        when(conversas.save(any(Conversa.class)))
                .thenAnswer(invocacao -> {
                    Conversa conversa = invocacao.getArgument(0);
                    conversa.setId(21L);
                    return conversa;
                });

        when(membros.findByConversaAndUsuario(any(Conversa.class), eq(usuario)))
                .thenReturn(java.util.Optional.of(new MembroConversa()));

        when(membros.findByConversaWithUsuario(any(Conversa.class)))
                .thenReturn(List.of());

        when(mensagens.findTopByConversaOrderByCriadoEmDesc(any(Conversa.class)))
                .thenReturn(java.util.Optional.empty());

        // Act
        var resultado = equipeService.abrirDireta(0);

        // Assert
        assertEquals(21L, resultado.id());
        verify(conversas).findByChaveDireta("0:1");
    }

    @Test
    void deveReutilizarConversaDiretaSemCriarNovosMembros() {
        // Arrange
        Usuario outroUsuario = new Usuario();
        outroUsuario.setId(2);
        outroUsuario.setNome("Maria");

        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.DIRETA);
        conversa.setCriadoPor(usuario);

        MembroConversa membroExistente = new MembroConversa();
        membroExistente.setConversa(conversa);
        membroExistente.setUsuario(usuario);

        when(usuarios.findById(2))
                .thenReturn(java.util.Optional.of(outroUsuario));

        when(conversas.findByChaveDireta("1:2"))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membroExistente));

        when(membros.findByConversaWithUsuario(conversa))
                .thenReturn(List.of(membroExistente));

        when(mensagens.findTopByConversaOrderByCriadoEmDesc(conversa))
                .thenReturn(java.util.Optional.empty());

        // Act
        var resultado = equipeService.abrirDireta(2);

        // Assert
        assertNotNull(resultado);
        assertEquals(10L, resultado.id());

        verify(conversas, never()).save(any(Conversa.class));
        verify(membros, never()).save(any(MembroConversa.class));
    }


    @Test
    void deveRejeitarCriacaoDeGrupoComTituloVazio() {
        // Arrange
        String titulo = "   ";
        List<Integer> participantes = List.of(2);

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.criarGrupo(titulo, participantes)
        );

        verify(conversas, never()).save(any(Conversa.class));
    }

    @Test
    void deveRejeitarCriacaoDeGrupoComTituloAcimaDeOitentaCaracteres() {
        // Arrange
        String titulo = "A".repeat(81);
        List<Integer> participantes = List.of(2);

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.criarGrupo(titulo, participantes)
        );

        verify(conversas, never()).save(any(Conversa.class));
    }

    @Test
    void deveRejeitarCriacaoDeGrupoComListaDeParticipantesVazia() {
        // Arrange
        String titulo = "Equipe de desenvolvimento";

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.criarGrupo(titulo, List.of())
        );

        verify(conversas, never()).save(any(Conversa.class));
    }

    @Test
    void deveRejeitarCriacaoDeGrupoComListaDeParticipantesNula() {
        // Arrange
        String titulo = "Equipe de desenvolvimento";

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.criarGrupo(titulo, null)
        );

        verify(conversas, never()).save(any(Conversa.class));
    }


    @Test
    void deveCriarGrupoComParticipantesValidos() {
        // Arrange
        Usuario participante = new Usuario();
        participante.setId(2);
        participante.setNome("Maria");

        when(conversas.save(any(Conversa.class)))
                .thenAnswer(invocacao -> {
                    Conversa conversa = invocacao.getArgument(0);
                    conversa.setId(30L);
                    return conversa;
                });

        when(usuarios.findById(2))
                .thenReturn(java.util.Optional.of(participante));

        when(membros.countByConversa(any(Conversa.class)))
                .thenReturn(2L);

        when(membros.findByConversaWithUsuario(any(Conversa.class)))
                .thenReturn(List.of());

        when(mensagens.findTopByConversaOrderByCriadoEmDesc(any(Conversa.class)))
                .thenReturn(java.util.Optional.empty());

        when(membros.findByConversaAndUsuario(
                any(Conversa.class), eq(usuario)
        )).thenReturn(java.util.Optional.of(new MembroConversa()));

        // Act
        var resultado = equipeService.criarGrupo(
                "  Equipe Java  ",
                List.of(2)
        );

        // Assert
        assertNotNull(resultado);
        assertEquals(30L, resultado.id());
        assertEquals("Equipe Java", resultado.tituloExibicao());

        verify(conversas).save(any(Conversa.class));
        verify(membros, times(2)).save(any(MembroConversa.class));
    }

    @Test
    void deveIgnorarParticipantesNulosERepetidosNaCriacaoDoGrupo() {
        // Arrange
        Usuario participante = new Usuario();
        participante.setId(2);
        participante.setNome("Maria");

        when(conversas.save(any(Conversa.class)))
                .thenAnswer(invocacao -> {
                    Conversa conversa = invocacao.getArgument(0);
                    conversa.setId(31L);
                    return conversa;
                });

        when(usuarios.findById(2))
                .thenReturn(java.util.Optional.of(participante));

        when(membros.countByConversa(any(Conversa.class)))
                .thenReturn(2L);

        when(membros.findByConversaWithUsuario(any(Conversa.class)))
                .thenReturn(List.of());

        when(mensagens.findTopByConversaOrderByCriadoEmDesc(any(Conversa.class)))
                .thenReturn(java.util.Optional.empty());

        when(membros.findByConversaAndUsuario(
                any(Conversa.class), eq(usuario)
        )).thenReturn(java.util.Optional.of(new MembroConversa()));

        // Act
        var resultado = equipeService.criarGrupo(
                "Equipe Java",
                java.util.Arrays.asList(null, 2, 2)
        );


        // Assert
        assertNotNull(resultado);
        assertEquals(31L, resultado.id());

        verify(usuarios, times(1)).findById(2);
        verify(membros, times(2)).save(any(MembroConversa.class));
    }

    @Test
    void deveIgnorarProprioCriadorNaListaDeParticipantesDoGrupo() {
        // Arrange
        Usuario participante = new Usuario();
        participante.setId(2);
        participante.setNome("Maria");

        when(conversas.save(any(Conversa.class)))
                .thenAnswer(invocacao -> {
                    Conversa conversa = invocacao.getArgument(0);
                    conversa.setId(32L);
                    return conversa;
                });

        when(usuarios.findById(2))
                .thenReturn(java.util.Optional.of(participante));

        when(membros.countByConversa(any(Conversa.class)))
                .thenReturn(2L);

        when(membros.findByConversaWithUsuario(any(Conversa.class)))
                .thenReturn(List.of());

        when(mensagens.findTopByConversaOrderByCriadoEmDesc(any(Conversa.class)))
                .thenReturn(java.util.Optional.empty());

        when(membros.findByConversaAndUsuario(
                any(Conversa.class), eq(usuario)
        )).thenReturn(java.util.Optional.of(new MembroConversa()));

        // Act
        var resultado = equipeService.criarGrupo(
                "Equipe Java",
                List.of(1, 2)
        );

        // Assert
        assertEquals(32L, resultado.id());

        verify(usuarios, never()).findById(1);
        verify(membros, times(2)).save(any(MembroConversa.class));
    }

    @Test
    void deveRejeitarGrupoComMenosDeDoisMembros() {
        // Arrange
        when(conversas.save(any(Conversa.class)))
                .thenAnswer(invocacao -> {
                    Conversa conversa = invocacao.getArgument(0);
                    conversa.setId(33L);
                    return conversa;
                });

        when(membros.countByConversa(any(Conversa.class)))
                .thenReturn(1L);

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.criarGrupo("Equipe Java", List.of(1))
        );
    }

    @Test
    void deveAdicionarNovoMembroAoGrupo() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        MembroConversa membroDoCriador = new MembroConversa();
        membroDoCriador.setConversa(conversa);
        membroDoCriador.setUsuario(usuario);

        Usuario participante = new Usuario();
        participante.setId(2);
        participante.setNome("Maria");

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(usuarios.findById(2))
                .thenReturn(java.util.Optional.of(participante));

        when(membros.existsByConversaAndUsuario(conversa, participante))
                .thenReturn(false);

        when(membros.findByConversaWithUsuario(conversa)).thenReturn(List.of());
        when(mensagens.findTopByConversaOrderByCriadoEmDesc(conversa))
                .thenReturn(java.util.Optional.empty());

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membroDoCriador));

        // Act
        var resultado = equipeService.adicionarMembro(10L, 2);

        // Assert
        assertNotNull(resultado);
        verify(membros).save(any(MembroConversa.class));
    }

    @Test
    void naoDeveDuplicarMembroJaExistenteNoGrupo() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        MembroConversa membroDoCriador = new MembroConversa();
        membroDoCriador.setConversa(conversa);
        membroDoCriador.setUsuario(usuario);

        Usuario participante = new Usuario();
        participante.setId(2);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(usuarios.findById(2))
                .thenReturn(java.util.Optional.of(participante));

        when(membros.existsByConversaAndUsuario(conversa, participante))
                .thenReturn(true);

        when(membros.findByConversaWithUsuario(conversa)).thenReturn(List.of());
        when(mensagens.findTopByConversaOrderByCriadoEmDesc(conversa))
                .thenReturn(java.util.Optional.empty());

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membroDoCriador));

        // Act
        equipeService.adicionarMembro(10L, 2);

        // Assert
        verify(membros, never()).save(any(MembroConversa.class));
    }

    @Test
    void deveImpedirQueUsuarioQueNaoECriadorAdicioneMembro() {
        // Arrange
        Usuario criador = new Usuario();
        criador.setId(2);

        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(criador);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        // Act
        // Assert
        assertThrows(
                AcessoNegadoException.class,
                () -> equipeService.adicionarMembro(10L, 3)
        );

        verify(usuarios, never()).findById(3);
        verify(membros, never()).save(any(MembroConversa.class));
    }

    @Test
    void deveRemoverMembroDoGrupo() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        Usuario participante = new Usuario();
        participante.setId(2);

        MembroConversa membro = new MembroConversa();
        membro.setConversa(conversa);
        membro.setUsuario(participante);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(usuarios.findById(2))
                .thenReturn(java.util.Optional.of(participante));

        when(membros.findByConversaAndUsuario(conversa, participante))
                .thenReturn(java.util.Optional.of(membro));

        // Act
        equipeService.removerMembro(10L, 2);

        // Assert
        verify(membros).delete(membro);
    }

    @Test
    void deveImpedirAdicionarMembroEmConversaDireta() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.DIRETA);
        conversa.setCriadoPor(usuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.adicionarMembro(10L, 2)
        );

        verify(usuarios, never()).findById(2);
    }

    @Test
    void deveImpedirAdicionarMembroComIdNulo() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.adicionarMembro(10L, null)
        );

        verify(usuarios, never()).findById(any());
    }

    @Test
    void deveLancarExcecaoAoAdicionarMembroEmConversaInexistente() {
        // Arrange
        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.empty());

        // Act
        // Assert
        assertThrows(
                EquipeNaoEncontradoException.class,
                () -> equipeService.adicionarMembro(10L, 2)
        );
    }

    @Test
    void deveLancarExcecaoAoAdicionarUsuarioInexistente() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(usuarios.findById(2))
                .thenReturn(java.util.Optional.empty());

        // Act
        // Assert
        assertThrows(
                UsuarioNaoEncontradoException.class,
                () -> equipeService.adicionarMembro(10L, 2)
        );
    }

    @Test
    void deveImpedirRemoverMembroDeConversaDireta() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.DIRETA);
        conversa.setCriadoPor(usuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.removerMembro(10L, 2)
        );

        verify(usuarios, never()).findById(2);
    }

    @Test
    void deveImpedirQueUsuarioQueNaoECriadorRemovaMembro() {
        // Arrange
        Usuario criador = new Usuario();
        criador.setId(2);

        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(criador);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        // Act
        // Assert
        assertThrows(
                AcessoNegadoException.class,
                () -> equipeService.removerMembro(10L, 3)
        );

        verify(usuarios, never()).findById(3);
    }

    @Test
    void deveImpedirCriadorDeRemoverProprioMembro() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(usuarios.findById(1))
                .thenReturn(java.util.Optional.of(usuario));

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.removerMembro(10L, 1)
        );

        verify(membros, never()).delete(any(MembroConversa.class));
    }

    @Test
    void deveLancarExcecaoAoRemoverUsuarioQueNaoEMembro() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        Usuario participante = new Usuario();
        participante.setId(2);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(usuarios.findById(2))
                .thenReturn(java.util.Optional.of(participante));

        when(membros.findByConversaAndUsuario(conversa, participante))
                .thenReturn(java.util.Optional.empty());

        // Act
        // Assert
        assertThrows(
                EquipeNaoEncontradoException.class,
                () -> equipeService.removerMembro(10L, 2)
        );

        verify(membros, never()).delete(any(MembroConversa.class));
    }

    @Test
    void deveListarMensagensDaConversa() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        MembroConversa membro = new MembroConversa();
        membro.setConversa(conversa);
        membro.setUsuario(usuario);

        Mensagem maisAntiga = new Mensagem();
        maisAntiga.setId(1L);
        maisAntiga.setConversa(conversa);
        maisAntiga.setAutor(usuario);
        maisAntiga.setTexto("Primeira mensagem");
        maisAntiga.setCriadoEm(
                java.time.LocalDateTime.of(2026, 12, 1, 10, 0)
        );

        Mensagem maisRecente = new Mensagem();
        maisRecente.setId(2L);
        maisRecente.setConversa(conversa);
        maisRecente.setAutor(usuario);
        maisRecente.setTexto("Segunda mensagem");
        maisRecente.setCriadoEm(
                java.time.LocalDateTime.of(2026, 12, 1, 11, 0)
        );

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membro));

        when(mensagens.findTop100ByConversaOrderByCriadoEmDesc(conversa))
                .thenReturn(List.of(maisRecente, maisAntiga));

        // Act
        var resultado = equipeService.listarMensagens(10L);

        // Assert
        assertEquals(2, resultado.size());
        assertEquals("Primeira mensagem", resultado.get(0).texto());
        assertEquals("Segunda mensagem", resultado.get(1).texto());
    }

    @Test
    void deveEnviarMensagemComTextoValido() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        MembroConversa membro = new MembroConversa();
        membro.setConversa(conversa);
        membro.setUsuario(usuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membro));

        when(mensagens.save(any(Mensagem.class)))
                .thenAnswer(invocacao -> {
                    Mensagem mensagem = invocacao.getArgument(0);
                    mensagem.setId(1L);
                    return mensagem;
                });

        // Act
        var resultado = equipeService.enviar(10L, "Olá, equipe!");

        // Assert
        assertNotNull(resultado);
        assertEquals("Olá, equipe!", resultado.texto());
        verify(mensagens).save(any(Mensagem.class));
    }

    @Test
    void deveRejeitarEnvioDeMensagemVazia() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        MembroConversa membro = new MembroConversa();
        membro.setConversa(conversa);
        membro.setUsuario(usuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membro));

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.enviar(10L, "   ")
        );

        verify(mensagens, never()).save(any(Mensagem.class));
    }

    @Test
    void deveRejeitarMensagemAcimaDeDoisMilCaracteres() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        MembroConversa membro = new MembroConversa();
        membro.setConversa(conversa);
        membro.setUsuario(usuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membro));

        String texto = "A".repeat(2001);

        // Act
        // Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.enviar(10L, texto)
        );

        verify(mensagens, never()).save(any(Mensagem.class));
    }

    @Test
    void deveEditarPropriaMensagem() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        MembroConversa membro = new MembroConversa();
        membro.setConversa(conversa);
        membro.setUsuario(usuario);

        Mensagem mensagem = new Mensagem();
        mensagem.setId(1L);
        mensagem.setConversa(conversa);
        mensagem.setAutor(usuario);
        mensagem.setTexto("Texto antigo");

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membro));

        when(mensagens.findByIdAndConversa(1L, conversa))
                .thenReturn(java.util.Optional.of(mensagem));

        // Act
        var resultado = equipeService.editarMensagem(
                10L, 1L, "Texto atualizado"
        );

        // Assert
        assertEquals("Texto atualizado", resultado.texto());
        verify(mensagens, never()).save(any(Mensagem.class));
    }

    @Test
    void deveImpedirEditarMensagemDeOutroUsuarioNoGrupo() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        Usuario outroAutor = new Usuario();
        outroAutor.setId(2);

        MembroConversa membro = new MembroConversa();
        membro.setConversa(conversa);
        membro.setUsuario(usuario);

        Mensagem mensagem = new Mensagem();
        mensagem.setId(1L);
        mensagem.setConversa(conversa);
        mensagem.setAutor(outroAutor);
        mensagem.setTexto("Mensagem de outro usuário");

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membro));

        when(mensagens.findByIdAndConversa(1L, conversa))
                .thenReturn(java.util.Optional.of(mensagem));

        // Act
        // Assert
        assertThrows(
                AcessoNegadoException.class,
                () -> equipeService.editarMensagem(
                        10L, 1L, "Tentativa de edição"
                )
        );
    }

    @Test
    void deveRemoverPropriaMensagem() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        MembroConversa membro = new MembroConversa();
        membro.setConversa(conversa);
        membro.setUsuario(usuario);

        Mensagem mensagem = new Mensagem();
        mensagem.setId(1L);
        mensagem.setConversa(conversa);
        mensagem.setAutor(usuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membro));

        when(mensagens.findByIdAndConversa(1L, conversa))
                .thenReturn(java.util.Optional.of(mensagem));

        // Act
        equipeService.removerMensagem(10L, 1L);

        // Assert
        verify(mensagens).delete(mensagem);
    }

    @Test
    void deveLancarExcecaoAoEditarMensagemInexistente() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        MembroConversa membro = new MembroConversa();
        membro.setConversa(conversa);
        membro.setUsuario(usuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membro));

        when(mensagens.findByIdAndConversa(1L, conversa))
                .thenReturn(java.util.Optional.empty());

        // Act
        // Assert
        assertThrows(
                EquipeNaoEncontradoException.class,
                () -> equipeService.editarMensagem(
                        10L, 1L, "Novo texto"
                )
        );
    }

    @Test
    void deveMarcarConversaComoLida() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        MembroConversa membro = new MembroConversa();
        membro.setId(1L);
        membro.setConversa(conversa);
        membro.setUsuario(usuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membro));

        // Act
        equipeService.marcarLeitura(10L);

        // Assert
        assertNotNull(membro.getLastReadEm());
        verify(membros).save(membro);
    }

    @Test
    void deveLancarExcecaoAoMarcarConversaInexistenteComoLida() {
        // Arrange
        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.empty());

        // Act
        // Assert
        assertThrows(
                EquipeNaoEncontradoException.class,
                () -> equipeService.marcarLeitura(10L)
        );

        verify(membros, never()).save(any(MembroConversa.class));
    }

    @Test
    void deveRetornarQuantidadeDeMensagensNaoLidas() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        conversa.setCriadoPor(usuario);

        MembroConversa membro = new MembroConversa();
        membro.setConversa(conversa);
        membro.setUsuario(usuario);
        membro.setLastReadEm(null);

        when(conversas.findFirstByTipo(TipoConversa.RECADO))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByUsuarioWithConversa(usuario))
                .thenReturn(List.of(membro));

        when(mensagens.countByConversaAndAutorNot(conversa, usuario))
                .thenReturn(5L);

        // Act
        var resultado = equipeService.naoLidas();

        // Assert
        assertNotNull(resultado);
        assertEquals(5, resultado.total());
    }

    @Test
    void deveImpedirUsuarioComumDePublicarRecado() {
        // Arrange
        usuario.setCargo(Cargo.CONTADOR);

        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.RECADO);
        conversa.setCriadoPor(usuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        // Act
        // Assert
        assertThrows(
                AcessoNegadoException.class,
                () -> equipeService.enviar(10L, "Comunicado importante")
        );

        verify(mensagens, never()).save(any(Mensagem.class));
    }

    @Test
    void devePermitirAdministradorPublicarRecado() {
        // Arrange
        usuario.setCargo(Cargo.ADMINISTRADOR);

        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.RECADO);
        conversa.setCriadoPor(usuario);

        MembroConversa membro = new MembroConversa();
        membro.setConversa(conversa);
        membro.setUsuario(usuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(conversas.findFirstByTipo(TipoConversa.RECADO))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membro));

        when(mensagens.save(any(Mensagem.class)))
                .thenAnswer(invocacao -> {
                    Mensagem mensagem = invocacao.getArgument(0);
                    mensagem.setId(1L);
                    return mensagem;
                });

        // Act
        var resultado = equipeService.enviar(10L, "Comunicado administrativo");

        // Assert
        assertNotNull(resultado);
        assertEquals("Comunicado administrativo", resultado.texto());
        verify(mensagens).save(any(Mensagem.class));
    }

    @Test
    void devePermitirGerentePublicarRecado() {
        // Arrange
        usuario.setCargo(Cargo.GERENTE);

        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.RECADO);
        conversa.setCriadoPor(usuario);

        MembroConversa membro = new MembroConversa();
        membro.setConversa(conversa);
        membro.setUsuario(usuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(conversas.findFirstByTipo(TipoConversa.RECADO))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membro));

        when(mensagens.save(any(Mensagem.class)))
                .thenAnswer(invocacao -> {
                    Mensagem mensagem = invocacao.getArgument(0);
                    mensagem.setId(1L);
                    return mensagem;
                });

        // Act
        var resultado = equipeService.enviar(10L, "Comunicado da gerência");

        // Assert
        assertNotNull(resultado);
        assertEquals("Comunicado da gerência", resultado.texto());
        verify(mensagens).save(any(Mensagem.class));
    }

    @Test
    void deveImpedirUsuarioComumDeEditarMensagemDeRecadoDeOutraPessoa() {
        // Arrange
        usuario.setCargo(Cargo.CONTADOR);

        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.RECADO);
        conversa.setCriadoPor(usuario);

        Usuario outroAutor = new Usuario();
        outroAutor.setId(2);
        outroAutor.setCargo(Cargo.ADMINISTRADOR);

        Mensagem mensagem = new Mensagem();
        mensagem.setId(1L);
        mensagem.setConversa(conversa);
        mensagem.setAutor(outroAutor);
        mensagem.setTexto("Recado original");

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(conversas.findFirstByTipo(TipoConversa.RECADO))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.existsByConversaAndUsuario(conversa, usuario))
                .thenReturn(true);

        when(mensagens.findByIdAndConversa(1L, conversa))
                .thenReturn(java.util.Optional.of(mensagem));

        // Act
        // Assert
        assertThrows(
                AcessoNegadoException.class,
                () -> equipeService.editarMensagem(
                        10L, 1L, "Tentativa de alteração"
                )
        );

        verify(mensagens, never()).save(any(Mensagem.class));
    }

    @Test
    void deveLancarExcecaoAoRemoverMensagemInexistente() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.DIRETA);

        MembroConversa membro = new MembroConversa();
        membro.setConversa(conversa);
        membro.setUsuario(usuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membro));

        when(mensagens.findByIdAndConversa(1L, conversa))
                .thenReturn(java.util.Optional.empty());

        // Act + Assert
        assertThrows(
                EquipeNaoEncontradoException.class,
                () -> equipeService.removerMensagem(10L, 1L)
        );

        verify(mensagens, never()).delete(any(Mensagem.class));
    }

    @Test
    void deveImpedirUsuarioDeRemoverMensagemDeOutraPessoaNoGrupo() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);

        MembroConversa membro = new MembroConversa();
        membro.setConversa(conversa);
        membro.setUsuario(usuario);

        Usuario outroAutor = new Usuario();
        outroAutor.setId(2);
        outroAutor.setCargo(Cargo.CONTADOR);

        Mensagem mensagem = new Mensagem();
        mensagem.setId(1L);
        mensagem.setConversa(conversa);
        mensagem.setAutor(outroAutor);
        mensagem.setTexto("Mensagem de outro usuário");

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(membro));

        when(mensagens.findByIdAndConversa(1L, conversa))
                .thenReturn(java.util.Optional.of(mensagem));

        // Act + Assert
        assertThrows(
                AcessoNegadoException.class,
                () -> equipeService.removerMensagem(10L, 1L)
        );

        verify(mensagens, never()).delete(any(Mensagem.class));
    }

    @Test
    void deveRetornarListaVaziaQuandoUsuarioNaoPossuirConversas() {
        // Arrange
        Conversa recado = new Conversa();
        recado.setId(10L);
        recado.setTipo(TipoConversa.RECADO);
        recado.setTitulo("Recados");
        recado.setCriadoPor(usuario);

        when(conversas.findFirstByTipo(TipoConversa.RECADO))
                .thenReturn(java.util.Optional.of(recado));

        when(membros.existsByConversaAndUsuario(recado, usuario))
                .thenReturn(true);

        when(membros.findByUsuarioWithConversa(usuario))
                .thenReturn(List.of());

        // Act
        var resultado = equipeService.listarConversas();

        // Assert
        assertNotNull(resultado);
        assertTrue(resultado.isEmpty());
    }


    @Test
    void deveListarConversasOrdenandoRecadosEGruposPorData() {
        // Arrange
        Conversa recado = new Conversa();
        recado.setId(10L);
        recado.setTipo(TipoConversa.RECADO);
        recado.setTitulo("Recados");
        recado.setCriadoPor(usuario);
        recado.setCriadoEm(java.time.LocalDateTime.of(2026, 12, 1, 8, 0));

        Conversa grupoAntigo = new Conversa();
        grupoAntigo.setId(20L);
        grupoAntigo.setTipo(TipoConversa.GRUPO);
        grupoAntigo.setTitulo("Grupo antigo");
        grupoAntigo.setCriadoPor(usuario);
        grupoAntigo.setCriadoEm(java.time.LocalDateTime.of(2026, 12, 2, 8, 0));

        Conversa grupoRecente = new Conversa();
        grupoRecente.setId(30L);
        grupoRecente.setTipo(TipoConversa.GRUPO);
        grupoRecente.setTitulo("Grupo recente");
        grupoRecente.setCriadoPor(usuario);
        grupoRecente.setCriadoEm(java.time.LocalDateTime.of(2026, 12, 3, 8, 0));

        MembroConversa membroRecado = new MembroConversa();
        membroRecado.setConversa(recado);
        membroRecado.setUsuario(usuario);

        MembroConversa membroGrupoAntigo = new MembroConversa();
        membroGrupoAntigo.setConversa(grupoAntigo);
        membroGrupoAntigo.setUsuario(usuario);

        MembroConversa membroGrupoRecente = new MembroConversa();
        membroGrupoRecente.setConversa(grupoRecente);
        membroGrupoRecente.setUsuario(usuario);

        when(conversas.findFirstByTipo(TipoConversa.RECADO))
                .thenReturn(java.util.Optional.of(recado));

        when(membros.existsByConversaAndUsuario(recado, usuario))
                .thenReturn(true);

        when(membros.findByUsuarioWithConversa(usuario))
                .thenReturn(List.of(
                        membroGrupoAntigo,
                        membroRecado,
                        membroGrupoRecente
                ));

        when(membros.findByConversaWithUsuario(recado))
                .thenReturn(List.of(membroRecado));

        when(membros.findByConversaWithUsuario(grupoAntigo))
                .thenReturn(List.of(membroGrupoAntigo));

        when(membros.findByConversaWithUsuario(grupoRecente))
                .thenReturn(List.of(membroGrupoRecente));

        when(mensagens.findTopByConversaOrderByCriadoEmDesc(recado))
                .thenReturn(java.util.Optional.empty());

        when(mensagens.findTopByConversaOrderByCriadoEmDesc(grupoAntigo))
                .thenReturn(java.util.Optional.empty());

        when(mensagens.findTopByConversaOrderByCriadoEmDesc(grupoRecente))
                .thenReturn(java.util.Optional.empty());

        when(mensagens.countByConversaAndAutorNot(recado, usuario))
                .thenReturn(0L);

        when(mensagens.countByConversaAndAutorNot(grupoAntigo, usuario))
                .thenReturn(0L);

        when(mensagens.countByConversaAndAutorNot(grupoRecente, usuario))
                .thenReturn(0L);

        // Act
        var resultado = equipeService.listarConversas();

        // Assert
        assertEquals(3, resultado.size());

        assertEquals("RECADO", resultado.get(0).tipo());
        assertEquals("Recados", resultado.get(0).tituloExibicao());

        assertEquals("Grupo recente", resultado.get(1).tituloExibicao());
        assertEquals("Grupo antigo", resultado.get(2).tituloExibicao());
    }


    @Test
    void deveListarEventosDoMesAtualQuandoAnoOuMesNaoForInformado() {
        // Arrange
        java.time.YearMonth periodoAtual = java.time.YearMonth.now();

        when(eventos.findByUsuarioAndDataBetweenOrderByDataAscHoraInicioAsc(
                usuario,
                periodoAtual.atDay(1),
                periodoAtual.atEndOfMonth()
        )).thenReturn(List.of());

        // Act
        var resultado = equipeService.listarEventos(null, null);

        // Assert
        assertNotNull(resultado);
        assertTrue(resultado.isEmpty());

        verify(eventos).findByUsuarioAndDataBetweenOrderByDataAscHoraInicioAsc(
                usuario,
                periodoAtual.atDay(1),
                periodoAtual.atEndOfMonth()
        );
    }

    @Test
    void deveListarEventosDoMesAtualQuandoMesNaoForInformado() {
        // Arrange
        java.time.YearMonth periodoAtual = java.time.YearMonth.now();

        when(eventos.findByUsuarioAndDataBetweenOrderByDataAscHoraInicioAsc(
                usuario,
                periodoAtual.atDay(1),
                periodoAtual.atEndOfMonth()
        )).thenReturn(List.of());

        // Act
        var resultado = equipeService.listarEventos(
                periodoAtual.getYear(), null
        );

        // Assert
        assertNotNull(resultado);
        assertTrue(resultado.isEmpty());

        verify(eventos).findByUsuarioAndDataBetweenOrderByDataAscHoraInicioAsc(
                usuario,
                periodoAtual.atDay(1),
                periodoAtual.atEndOfMonth()
        );
    }


    @Test
    void deveRejeitarCriacaoDeEventoQuandoDtoForNulo() {
        // Arrange
        EventoPessoalRequestDto dto = null;

        // Act + Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.criarEvento(dto)
        );

        verify(eventos, never()).save(any(EventoPessoal.class));
    }


    @Test
    void deveAtualizarSomenteTextoDoItemQuandoDemaisCamposForemNulos() {
        // Arrange
        ItemChecklist item = new ItemChecklist();
        item.setId(1L);
        item.setUsuario(usuario);
        item.setTexto("Texto antigo");
        item.setFeito(false);
        item.setOrdem(1);

        var dto = new ItemChecklistPatchDto(
                "Texto atualizado",
                null,
                null
        );

        when(checklist.findById(1L))
                .thenReturn(java.util.Optional.of(item));

        // Act
        var resultado = equipeService.atualizarItem(1L, dto);

        // Assert
        assertEquals("Texto atualizado", resultado.texto());
        assertFalse(resultado.feito());
        assertEquals(1, resultado.ordem());
    }


    @Test
    void deveAtualizarSomenteStatusFeitoDoItem() {
        // Arrange
        ItemChecklist item = new ItemChecklist();
        item.setId(1L);
        item.setUsuario(usuario);
        item.setTexto("Concluir documentação");
        item.setFeito(false);
        item.setOrdem(1);

        var dto = new ItemChecklistPatchDto(
                null,
                true,
                null
        );

        when(checklist.findById(1L))
                .thenReturn(java.util.Optional.of(item));

        // Act
        var resultado = equipeService.atualizarItem(1L, dto);

        // Assert
        assertEquals("Concluir documentação", resultado.texto());
        assertTrue(resultado.feito());
        assertEquals(1, resultado.ordem());
    }


    @Test
    void deveLancarExcecaoAoAtualizarItemInexistente() {
        // Arrange
        when(checklist.findById(99L))
                .thenReturn(java.util.Optional.empty());

        var dto = new ItemChecklistPatchDto(
                "Texto atualizado",
                true,
                2
        );

        // Act + Assert
        assertThrows(
                EquipeNaoEncontradoException.class,
                () -> equipeService.atualizarItem(99L, dto)
        );

        verify(checklist, never()).save(any(ItemChecklist.class));
    }



    @Test
    void deveCriarConversaDeRecadosQuandoNaoExistir() {
        // Arrange
        when(conversas.findFirstByTipo(TipoConversa.RECADO))
                .thenReturn(java.util.Optional.empty());

        when(membros.existsByConversaAndUsuario(
                any(Conversa.class), eq(usuario)))
                .thenReturn(true);

        when(membros.findByUsuarioWithConversa(usuario))
                .thenReturn(List.of());

        // Act
        List<ConversaResumoDto> resultado = equipeService.listarConversas();

        // Assert
        assertTrue(resultado.isEmpty());

        verify(conversas).save(any(Conversa.class));
    }


    @Test
    void deveImpedirListarMensagensQuandoUsuarioNaoForMembro() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.empty());

        // Act + Assert
        assertThrows(
                EquipeNaoEncontradoException.class,
                () -> equipeService.listarMensagens(10L)
        );

        verify(mensagens, never())
                .findTop100ByConversaOrderByCriadoEmDesc(any(Conversa.class));
    }


    @Test
    void deveImpedirEdicaoDeMensagemDeOutroUsuarioEmGrupo() {
        // Arrange
        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);

        Usuario outroUsuario = new Usuario();
        outroUsuario.setId(2);

        Mensagem mensagem = new Mensagem();
        mensagem.setId(20L);
        mensagem.setAutor(outroUsuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.findByConversaAndUsuario(conversa, usuario))
                .thenReturn(java.util.Optional.of(new MembroConversa()));

        when(mensagens.findByIdAndConversa(20L, conversa))
                .thenReturn(java.util.Optional.of(mensagem));

        // Act + Assert
        assertThrows(
                AcessoNegadoException.class,
                () -> equipeService.editarMensagem(10L, 20L, "Texto atualizado")
        );
    }


    @Test
    void deveImpedirEdicaoDeMensagemDeOutroUsuarioEmRecadosSemPermissao() {
        // Arrange
        usuario.setCargo(Cargo.FINANCEIRO);

        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.RECADO);

        Usuario outroUsuario = new Usuario();
        outroUsuario.setId(2);

        Mensagem mensagem = new Mensagem();
        mensagem.setId(20L);
        mensagem.setAutor(outroUsuario);

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.existsByConversaAndUsuario(
                any(Conversa.class), eq(usuario)))
                .thenReturn(true);

        when(conversas.findFirstByTipo(TipoConversa.RECADO))
                .thenReturn(java.util.Optional.of(conversa));

        when(mensagens.findByIdAndConversa(20L, conversa))
                .thenReturn(java.util.Optional.of(mensagem));

        // Act + Assert
        assertThrows(
                AcessoNegadoException.class,
                () -> equipeService.editarMensagem(10L, 20L, "Texto atualizado")
        );
    }


    @Test
    void devePermitirEdicaoDeMensagemDeOutroUsuarioPorAdministradorEmRecados() {
        // Arrange
        usuario.setCargo(Cargo.ADMINISTRADOR);

        Conversa conversa = new Conversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.RECADO);

        Usuario outroUsuario = new Usuario();
        outroUsuario.setId(2);
        outroUsuario.setNome("Outro usuário");

        Mensagem mensagem = new Mensagem();
        mensagem.setId(20L);
        mensagem.setAutor(outroUsuario);
        mensagem.setConversa(conversa);
        mensagem.setTexto("Texto original");
        mensagem.setCriadoEm(LocalDateTime.now());

        when(conversas.findById(10L))
                .thenReturn(java.util.Optional.of(conversa));

        when(conversas.findFirstByTipo(TipoConversa.RECADO))
                .thenReturn(java.util.Optional.of(conversa));

        when(membros.existsByConversaAndUsuario(
                any(Conversa.class), eq(usuario)))
                .thenReturn(true);

        when(mensagens.findByIdAndConversa(20L, conversa))
                .thenReturn(java.util.Optional.of(mensagem));

        // Act
        MensagemResponseDto resultado =
                equipeService.editarMensagem(10L, 20L, "Texto atualizado");

        // Assert
        assertEquals("Texto atualizado", resultado.texto());
        verify(mensagens).findByIdAndConversa(20L, conversa);
    }


    @Test
    void deveMontarResumoDeConversaDiretaComDadosDoOutroUsuario() {
        // Arrange
        Filial filial = new Filial();
        filial.setRazaoSocial("Paris 6");

        Usuario outroUsuario = new Usuario();
        outroUsuario.setId(2);
        outroUsuario.setNome("Maria");
        outroUsuario.setFoto("maria.png");
        outroUsuario.setCargo(Cargo.GERENTE);
        outroUsuario.setFilial(filial);

        Conversa recado = new Conversa();
        recado.setId(10L);
        recado.setTipo(TipoConversa.RECADO);

        Conversa direta = new Conversa();
        direta.setId(20L);
        direta.setTipo(TipoConversa.DIRETA);
        direta.setCriadoPor(usuario);
        direta.setCriadoEm(java.time.LocalDateTime.of(2026, 12, 1, 8, 0));

        MembroConversa membroDireto = new MembroConversa();
        membroDireto.setConversa(direta);
        membroDireto.setUsuario(usuario);

        MembroConversa membroOutro = new MembroConversa();
        membroOutro.setConversa(direta);
        membroOutro.setUsuario(outroUsuario);

        when(conversas.findFirstByTipo(TipoConversa.RECADO))
                .thenReturn(java.util.Optional.of(recado));

        when(membros.existsByConversaAndUsuario(recado, usuario))
                .thenReturn(true);

        when(membros.findByUsuarioWithConversa(usuario))
                .thenReturn(List.of(membroDireto));

        when(membros.findByConversaWithUsuario(direta))
                .thenReturn(List.of(membroDireto, membroOutro));

        when(mensagens.findTopByConversaOrderByCriadoEmDesc(direta))
                .thenReturn(java.util.Optional.empty());

        when(mensagens.countByConversaAndAutorNot(direta, usuario))
                .thenReturn(0L);

        // Act
        var resultado = equipeService.listarConversas();

        // Assert
        assertEquals(1, resultado.size());

        ConversaResumoDto dto = resultado.get(0);

        assertEquals("DIRETA", dto.tipo());
        assertEquals("Maria", dto.tituloExibicao());
        assertEquals("maria.png", dto.foto());
        assertEquals("GERENTE", dto.cargo());
        assertEquals("Paris 6", dto.filial());
        assertEquals(0, dto.naoLidas());
    }


    @Test
    void deveMontarResumoDeConversaDiretaSemCargoEFilial() {
        // Arrange
        Usuario outroUsuario = new Usuario();
        outroUsuario.setId(2);
        outroUsuario.setNome("Maria");
        outroUsuario.setFoto("maria.png");
        outroUsuario.setCargo(null);
        outroUsuario.setFilial(null);

        Conversa recado = new Conversa();
        recado.setId(10L);
        recado.setTipo(TipoConversa.RECADO);

        Conversa direta = new Conversa();
        direta.setId(20L);
        direta.setTipo(TipoConversa.DIRETA);
        direta.setCriadoEm(java.time.LocalDateTime.of(2026, 12, 1, 8, 0));

        MembroConversa membroDireto = new MembroConversa();
        membroDireto.setConversa(direta);
        membroDireto.setUsuario(usuario);

        MembroConversa membroOutro = new MembroConversa();
        membroOutro.setConversa(direta);
        membroOutro.setUsuario(outroUsuario);

        when(conversas.findFirstByTipo(TipoConversa.RECADO))
                .thenReturn(java.util.Optional.of(recado));

        when(membros.existsByConversaAndUsuario(recado, usuario))
                .thenReturn(true);

        when(membros.findByUsuarioWithConversa(usuario))
                .thenReturn(List.of(membroDireto));

        when(membros.findByConversaWithUsuario(direta))
                .thenReturn(List.of(membroDireto, membroOutro));

        when(mensagens.findTopByConversaOrderByCriadoEmDesc(direta))
                .thenReturn(java.util.Optional.empty());

        when(mensagens.countByConversaAndAutorNot(direta, usuario))
                .thenReturn(0L);

        // Act
        var resultado = equipeService.listarConversas();

        // Assert
        assertEquals(1, resultado.size());
        assertEquals("Maria", resultado.get(0).tituloExibicao());
        assertEquals(null, resultado.get(0).cargo());
        assertEquals(null, resultado.get(0).filial());
    }


    @Test
    void deveMontarResumoDeRecadosComUltimaMensagemEPermissaoDeEscrita() {
        // Arrange
        usuario.setCargo(Cargo.ADMINISTRADOR);

        Conversa recado = new Conversa();
        recado.setId(10L);
        recado.setTipo(TipoConversa.RECADO);
        recado.setTitulo("Recados");
        recado.setCriadoEm(java.time.LocalDateTime.of(2026, 12, 1, 8, 0));

        MembroConversa membro = new MembroConversa();
        membro.setConversa(recado);
        membro.setUsuario(usuario);

        Mensagem mensagem = new Mensagem();
        mensagem.setId(30L);
        mensagem.setConversa(recado);
        mensagem.setAutor(usuario);
        mensagem.setTexto("Comunicado importante");
        mensagem.setCriadoEm(java.time.LocalDateTime.of(2026, 12, 8, 9, 0));

        when(conversas.findFirstByTipo(TipoConversa.RECADO))
                .thenReturn(java.util.Optional.of(recado));

        when(membros.existsByConversaAndUsuario(recado, usuario))
                .thenReturn(true);

        when(membros.findByUsuarioWithConversa(usuario))
                .thenReturn(List.of(membro));

        when(membros.findByConversaWithUsuario(recado))
                .thenReturn(List.of(membro));

        when(mensagens.findTopByConversaOrderByCriadoEmDesc(recado))
                .thenReturn(java.util.Optional.of(mensagem));

        when(mensagens.countByConversaAndAutorNot(recado, usuario))
                .thenReturn(0L);

        // Act
        var resultado = equipeService.listarConversas();

        // Assert
        assertEquals(1, resultado.size());
        assertEquals("Comunicado importante", resultado.get(0).ultimaMensagem());
        assertEquals(mensagem.getCriadoEm(), resultado.get(0).ultimaEm());
        assertTrue(resultado.get(0).podeEscrever());
    }


    @Test
    void deveContarMensagensNaoLidasAposUltimaLeitura() {
        // Arrange
        Conversa recado = new Conversa();
        recado.setId(10L);
        recado.setTipo(TipoConversa.RECADO);

        java.time.LocalDateTime ultimaLeitura =
                java.time.LocalDateTime.of(2026, 12, 7, 10, 0);

        MembroConversa membro = new MembroConversa();
        membro.setConversa(recado);
        membro.setUsuario(usuario);
        membro.setLastReadEm(ultimaLeitura);

        when(conversas.findFirstByTipo(TipoConversa.RECADO))
                .thenReturn(java.util.Optional.of(recado));

        when(membros.existsByConversaAndUsuario(recado, usuario))
                .thenReturn(true);

        when(membros.findByUsuarioWithConversa(usuario))
                .thenReturn(List.of(membro));

        when(mensagens.countByConversaAndCriadoEmAfterAndAutorNot(
                recado, ultimaLeitura, usuario))
                .thenReturn(3L);

        // Act
        var resultado = equipeService.naoLidas();

        // Assert
        assertEquals(3, resultado.total());

        verify(mensagens).countByConversaAndCriadoEmAfterAndAutorNot(
                recado, ultimaLeitura, usuario);
    }


    @Test
    void deveRejeitarCriacaoDeEventoQuandoTituloForNulo() {
        // Arrange
        EventoPessoalRequestDto dto = new EventoPessoalRequestDto(
                null,
                java.time.LocalDate.now(),
                "10:00",
                null,
                false
        );

        // Act + Assert
        assertThrows(
                EquipeDadosInvalidosException.class,
                () -> equipeService.criarEvento(dto)
        );
    }


    @Test
    void deveCriarEventoComNotasNulas() {
        // Arrange
        EventoPessoalRequestDto dto = new EventoPessoalRequestDto(
                "Reunião",
                java.time.LocalDate.of(2026, 12, 10),
                "10:00",
                null,
                false
        );

        // Act
        EventoPessoalDto resultado = equipeService.criarEvento(dto);

        // Assert
        assertEquals("Reunião", resultado.titulo());
        assertEquals(null, resultado.notas());

        verify(eventos).save(any(EventoPessoal.class));
    }

    @Test
    void deveCriarEventoComNotasEmBranco() {
        // Arrange
        EventoPessoalRequestDto dto = new EventoPessoalRequestDto(
                "Reunião",
                LocalDate.of(2026, 12, 10),
                "10:00",
                "   ",
                false
        );

        // Act
        EventoPessoalDto resultado = equipeService.criarEvento(dto);

        // Assert
        assertEquals("Reunião", resultado.titulo());
        assertEquals(null, resultado.notas());
        verify(eventos).save(any(EventoPessoal.class));
    }

    @Test
    void deveCriarEventoComHoraNula() {
        // Arrange
        EventoPessoalRequestDto dto = new EventoPessoalRequestDto(
                "Reunião",
                LocalDate.of(2026, 12, 10),
                null,
                null,
                false
        );

        // Act
        EventoPessoalDto resultado = equipeService.criarEvento(dto);

        // Assert
        assertEquals("Reunião", resultado.titulo());
        assertEquals(null, resultado.horaInicio());
        verify(eventos).save(any(EventoPessoal.class));
    }

    @Test
    void deveCriarEventoComHoraIncluindoSegundos() {
        // Arrange
        EventoPessoalRequestDto dto = new EventoPessoalRequestDto(
                "Reunião",
                LocalDate.of(2026, 12, 10),
                "10:30:45",
                null,
                false
        );

        // Act
        EventoPessoalDto resultado = equipeService.criarEvento(dto);

        // Assert
        assertEquals("Reunião", resultado.titulo());
        assertEquals(LocalTime.of(10, 30, 45), resultado.horaInicio());
        verify(eventos).save(any(EventoPessoal.class));
    }

    @Test
    void deveCriarEventoComHoraEmBranco() {
        // Arrange
        EventoPessoalRequestDto dto = new EventoPessoalRequestDto(
                "Reunião",
                LocalDate.of(2026, 12, 10),
                "   ",
                null,
                false
        );

        // Act
        EventoPessoalDto resultado = equipeService.criarEvento(dto);

        // Assert
        assertEquals("Reunião", resultado.titulo());
        assertEquals(null, resultado.horaInicio());
        verify(eventos).save(any(EventoPessoal.class));
    }


}
