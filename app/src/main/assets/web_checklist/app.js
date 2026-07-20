// LBD Checklist AcroForm PWA Main Logic
// Uses pdf-lib for in-memory modifications and pdf.js for interactive rendering

let pdfDoc = null; // pdf-lib document instance (writable)
let pdfInstance = null; // pdf.js document instance (readable)
let currentPage = 1;
let totalPages = 0;
let pdfBytes = null; // Raw PDF bytes array

// Cache of fields state
let formFields = []; // List of field metadata: { name, type, page, value }
let stats = { recebido: 0, enviado: 0 };

// DOM Elements
const fileInput = document.getElementById('file-input');
const uploadBox = document.getElementById('upload-box');
const noFilePlaceholder = document.getElementById('no-file-placeholder');
const pdfViewerContainer = document.getElementById('pdf-viewer-container');
const navControls = document.getElementById('nav-controls');
const pageSelect = document.getElementById('page-select');
const pageIndicator = document.getElementById('page-indicator');
const searchInput = document.getElementById('search-input');
const loaderOverlay = document.getElementById('loader-overlay');
const loaderText = document.getElementById('loader-text');

const statRecebido = document.getElementById('stat-recebido');
const statEnviado = document.getElementById('stat-enviado');
const statProgresso = document.getElementById('stat-progresso');

const btnPrev = document.getElementById('btn-prev');
const btnNext = document.getElementById('btn-next');
const btnExport = document.getElementById('btn-export');
const btnClearPage = document.getElementById('btn-clear-page');
const btnFillRecebido = document.getElementById('btn-fill-recebido');

// Setup upload handlers
uploadBox.addEventListener('click', () => fileInput.click());
fileInput.addEventListener('change', handleFileSelect);

// Drag and drop handlers
uploadBox.addEventListener('dragover', (e) => {
    e.preventDefault();
    uploadBox.classList.add('border-blue-500', 'bg-blue-50');
});

uploadBox.addEventListener('dragleave', () => {
    uploadBox.classList.remove('border-blue-500', 'bg-blue-50');
});

uploadBox.addEventListener('drop', (e) => {
    e.preventDefault();
    uploadBox.classList.remove('border-blue-500', 'bg-blue-50');
    if (e.dataTransfer.files.length > 0) {
        fileInput.files = e.dataTransfer.files;
        handleFileSelect();
    }
});

// Load the selected PDF
async function handleFileSelect() {
    const file = fileInput.files[0];
    if (!file) return;

    showLoader("Lendo arquivo PDF oficial...");
    try {
        const fileReader = new FileReader();
        fileReader.onload = async function() {
            pdfBytes = new Uint8Array(this.result);
            await initializePDF();
        };
        fileReader.readAsArrayBuffer(file);
    } catch (error) {
        console.error("Erro ao carregar o PDF:", error);
        alert("Erro ao ler o PDF. Certifique-se de carregar um arquivo PDF válido.");
        hideLoader();
    }
}

// Initialize pdf-lib and pdf.js parallel states
async function initializePDF() {
    showLoader("Inicializando estruturas do PDF...");
    try {
        // 1. Initialize pdf-lib
        pdfDoc = await PDFLib.PDFDocument.load(pdfBytes);
        
        // 2. Initialize pdf.js
        const loadingTask = pdfjsLib.getDocument({ data: pdfBytes });
        pdfInstance = await loadingTask.promise;

        totalPages = pdfInstance.numPages;
        currentPage = 1;

        // 3. Extract and parse AcroForm fields
        showLoader("Analisando campos AcroForm...");
        const form = pdfDoc.getForm();
        const fields = form.getFields();
        formFields = [];

        fields.forEach(field => {
            const name = field.getName();
            const type = field.constructor.name;
            let value = false;

            if (type === 'PDFCheckBox') {
                value = field.isChecked();
                formFields.push({
                    name: name,
                    type: 'checkBox',
                    value: value
                });
            }
        });

        console.log(`Carregados ${formFields.length} checkboxes.`);

        // Enable UI Controls
        uploadBox.classList.add('hidden');
        noFilePlaceholder.classList.add('hidden');
        pdfViewerContainer.classList.remove('hidden');
        navControls.classList.remove('hidden');
        searchInput.removeAttribute('disabled');
        btnExport.removeAttribute('disabled');

        // Populate dropdown
        pageSelect.innerHTML = '';
        for (let i = 1; i <= totalPages; i++) {
            const option = document.createElement('option');
            option.value = i;
            option.textContent = `Página ${i}`;
            pageSelect.appendChild(option);
        }

        // Calculate initial stats
        updateStats();

        // Render current page
        await renderPage(currentPage);

    } catch (error) {
        console.error("Erro de inicialização do PDF:", error);
        alert("Falha ao inicializar o PDF. Esse arquivo contém campos de formulário AcroForm válidos?");
    } finally {
        hideLoader();
    }
}

// Render Page with Annotation Layer (Forms clickable)
async function renderPage(pageNum) {
    if (!pdfInstance) return;
    showLoader(`Renderizando Página ${pageNum}...`);

    try {
        // Clear previous render
        pdfViewerContainer.innerHTML = '';

        // Get Page
        const page = await pdfInstance.getPage(pageNum);
        const scale = calculateAdaptiveScale(page);
        const viewport = page.getViewport({ scale: scale });

        // 1. Create page container
        const pageDiv = document.createElement('div');
        pageDiv.className = 'pdf-page-container';
        pageDiv.style.width = `${viewport.width}px`;
        pageDiv.style.height = `${viewport.height}px`;

        // 2. Create Canvas
        const canvas = document.createElement('canvas');
        const context = canvas.getContext('2d');
        canvas.width = viewport.width;
        canvas.height = viewport.height;
        pageDiv.appendChild(canvas);

        // Render PDF content onto Canvas
        const renderContext = {
            canvasContext: context,
            viewport: viewport
        };
        await page.render(renderContext).promise;

        // 3. Create Annotation Layer Container
        const annotationLayerDiv = document.createElement('div');
        annotationLayerDiv.className = 'annotationLayer';
        annotationLayerDiv.style.width = `${viewport.width}px`;
        annotationLayerDiv.style.height = `${viewport.height}px`;
        pageDiv.appendChild(annotationLayerDiv);

        // Fetch and render annotations with Form fields enabled
        const annotations = await page.getAnnotations();
        
        const annotationParameters = {
            viewport: viewport.clone({ dontFlip: true }),
            div: annotationLayerDiv,
            annotations: annotations,
            page: page,
            imageResourcesPath: '',
            renderInteractiveForms: true
        };

        // Render annotation layer
        pdfjsLib.AnnotationLayer.render(annotationParameters);

        // Append page to viewer container
        pdfViewerContainer.appendChild(pageDiv);

        // Sync visual checkboxes with current pdf-lib state
        syncCheckboxesOnPage(annotationLayerDiv, pageNum);

        // Update indicator
        pageSelect.value = pageNum;
        pageIndicator.textContent = `${pageNum} de ${totalPages}`;
        currentPage = pageNum;

    } catch (error) {
        console.error("Erro ao renderizar a página:", error);
    } finally {
        hideLoader();
    }
}

// Calculate adaptive viewport scale based on window width
function calculateAdaptiveScale(page) {
    const unscaledViewport = page.getViewport({ scale: 1 });
    const screenWidth = window.innerWidth;
    
    // Desktop layout allows sidebar, tablet full screens
    const maxWidth = screenWidth > 768 ? screenWidth - 360 : screenWidth - 32;
    const targetWidth = Math.min(maxWidth, 900); // Max size constraint

    return targetWidth / unscaledViewport.width;
}

// Sync states to HTML checkboxes inside the annotationLayer
function syncCheckboxesOnPage(layerDiv, pageNum) {
    const form = pdfDoc.getForm();
    const checkboxes = layerDiv.querySelectorAll('input[type="checkbox"]');

    checkboxes.forEach(input => {
        const name = input.name;
        if (!name) return;

        try {
            const field = form.getField(name);
            if (field && field.constructor.name === 'PDFCheckBox') {
                const isChecked = field.isChecked();
                input.checked = isChecked;

                // Bind click change event directly to pdf-lib state sync
                input.addEventListener('change', async (e) => {
                    const checked = e.target.checked;
                    if (checked) {
                        field.check();
                    } else {
                        field.uncheck();
                    }
                    
                    // Sync in memory state list
                    const cachedField = formFields.find(f => f.name === name);
                    if (cachedField) cachedField.value = checked;

                    updateStats();
                });

                // Style parent container to look polished and tap-friendly on tablets
                const parent = input.parentElement;
                if (parent) {
                    parent.style.borderRadius = '4px';
                    parent.style.border = '1px solid transparent';
                    parent.style.backgroundColor = isChecked 
                        ? (name.startsWith('recebido') ? 'rgba(16, 185, 129, 0.25)' : 'rgba(37, 99, 235, 0.25)') 
                        : 'rgba(0, 0, 0, 0.03)';
                }
            }
        } catch (err) {
            console.warn(`Erro ao sincronizar campo: ${name}`, err);
        }
    });
}

// Update the statistics in top bar
function updateStats() {
    let recebidos = 0;
    let enviados = 0;
    let totalCheckboxes = 0;

    const form = pdfDoc.getForm();
    const fields = form.getFields();

    fields.forEach(field => {
        if (field.constructor.name === 'PDFCheckBox') {
            totalCheckboxes++;
            const name = field.getName();
            const isChecked = field.isChecked();

            if (isChecked) {
                if (name.startsWith('recebido')) {
                    recebidos++;
                } else if (name.startsWith('envio')) {
                    enviados++;
                }
            }
        }
    });

    stats.recebido = recebidos;
    stats.enviado = enviados;

    // We have 2 checkboxes per item (Recebido and Envio). Max total items = totalCheckboxes / 2
    const totalItems = Math.max(1, Math.round(totalCheckboxes / 2));
    const totalPossibleCheckmarks = totalCheckboxes;
    const currentCheckmarks = recebidos + enviados;
    const progressPercent = Math.min(100, Math.round((currentCheckmarks / totalPossibleCheckmarks) * 100));

    // Update UI counters
    statRecebido.textContent = `${recebidos} / ${totalItems}`;
    statEnviado.textContent = `${enviados} / ${totalItems}`;
    statProgresso.textContent = `${progressPercent}%`;
}

// Navigation Listeners
btnPrev.addEventListener('click', () => {
    if (currentPage > 1) {
        renderPage(currentPage - 1);
    }
});

btnNext.addEventListener('click', () => {
    if (currentPage < totalPages) {
        renderPage(currentPage + 1);
    }
});

pageSelect.addEventListener('change', (e) => {
    const targetPage = parseInt(e.target.value);
    renderPage(targetPage);
});

// Search functionality (Jump to page of found field)
searchInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') {
        const query = searchInput.value.trim().toUpperCase();
        if (!query) return;

        // Try to find a field matching the query (e.g. ESL6AA)
        const form = pdfDoc.getForm();
        const fields = form.getFields();
        let foundPage = null;

        for (const field of fields) {
            const name = field.getName().toUpperCase();
            if (name.includes(query)) {
                // Parse page number from field name like: recebido_ESL6AA_p4
                const pageMatch = name.match(/_P(\d+)/i);
                if (pageMatch) {
                    foundPage = parseInt(pageMatch[1]);
                    break;
                }
            }
        }

        if (foundPage && foundPage <= totalPages) {
            renderPage(foundPage);
            // Highlight search matching inputs temporarily
            setTimeout(() => {
                const inputs = pdfViewerContainer.querySelectorAll('input[type="checkbox"]');
                inputs.forEach(input => {
                    if (input.name.toUpperCase().includes(query)) {
                        const parent = input.parentElement;
                        if (parent) {
                            parent.classList.add('ring-4', 'ring-amber-500', 'ring-offset-2');
                            setTimeout(() => {
                                parent.classList.remove('ring-4', 'ring-amber-500', 'ring-offset-2');
                            }, 3000);
                        }
                    }
                });
            }, 500);
        } else {
            alert(`Nenhum item ou etiqueta contendo "${query}" foi localizado!`);
        }
    }
});

// Clear Page Quick Action
btnClearPage.addEventListener('click', async () => {
    if (!confirm("Tem certeza que deseja desmarcar TODOS os checkboxes desta página?")) return;
    
    showLoader("Limpando página...");
    const form = pdfDoc.getForm();
    const pageCheckboxes = pdfViewerContainer.querySelectorAll('input[type="checkbox"]');
    
    pageCheckboxes.forEach(input => {
        const name = input.name;
        try {
            const field = form.getField(name);
            field.uncheck();
            input.checked = false;
            
            // Sync background colors
            const parent = input.parentElement;
            if (parent) parent.style.backgroundColor = 'rgba(0, 0, 0, 0.03)';
        } catch (e) {}
    });

    updateStats();
    hideLoader();
});

// Fill Page Recebido Quick Action
btnFillRecebido.addEventListener('click', async () => {
    showLoader("Marcando como recebido...");
    const form = pdfDoc.getForm();
    const pageCheckboxes = pdfViewerContainer.querySelectorAll('input[type="checkbox"]');
    
    pageCheckboxes.forEach(input => {
        const name = input.name;
        if (name.startsWith('recebido')) {
            try {
                const field = form.getField(name);
                field.check();
                input.checked = true;
                
                // Sync background color
                const parent = input.parentElement;
                if (parent) parent.style.backgroundColor = 'rgba(16, 185, 129, 0.25)';
            } catch (e) {}
        }
    });

    updateStats();
    hideLoader();
});

// Export Completed PDF to client local storage
btnExport.addEventListener('click', async () => {
    if (!pdfDoc) return;
    showLoader("Finalizando e exportando PDF...");

    try {
        // Save modifications to PDF Bytes
        const modifiedPdfBytes = await pdfDoc.save();

        // Trigger safe file download
        const blob = new Blob([modifiedPdfBytes], { type: 'application/pdf' });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        
        const timestamp = Math.floor(Date.now() / 1000);
        a.href = url;
        a.download = `Checklist_LBD_Preenchido_${timestamp}.pdf`;
        document.body.appendChild(a);
        a.click();
        
        // Clean up
        setTimeout(() => {
            document.body.removeChild(a);
            window.URL.revokeObjectURL(url);
        }, 100);

    } catch (e) {
        console.error("Erro ao exportar PDF:", e);
        alert("Ocorreu um erro ao gerar o arquivo PDF.");
    } finally {
        hideLoader();
    }
});

// Loader Utilities
function showLoader(text) {
    loaderText.textContent = text;
    loaderOverlay.classList.remove('hidden');
}

function hideLoader() {
    loaderOverlay.classList.add('hidden');
}

// Service worker trigger manual update if needed
let deferredPrompt;
window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    deferredPrompt = e;
    document.getElementById('btn-install').classList.remove('hidden');
});

document.getElementById('btn-install').addEventListener('click', async () => {
    if (deferredPrompt) {
        deferredPrompt.prompt();
        const { outcome } = await deferredPrompt.userChoice;
        if (outcome === 'accepted') {
            document.getElementById('btn-install').classList.add('hidden');
        }
        deferredPrompt = null;
    }
});
