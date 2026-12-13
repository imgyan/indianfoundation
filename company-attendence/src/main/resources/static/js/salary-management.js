(function () {
    "use strict";

    const state = {
        loaded: false,
        busy: false,
        role: "EMPLOYEE",
        tab: "overview",
        employees: [],
        selectedEmployee: "",
        structures: [],
        revisions: [],
        payslips: [],
        employeePayslips: [],
        year: new Date().getFullYear(),
        month: new Date().getMonth() + 1
    };

    const money = value => new Intl.NumberFormat("en-IN", {
        style: "currency", currency: "INR", maximumFractionDigits: 2
    }).format(Number(value || 0));

    const escapeHtml = value => String(value ?? "").replace(/[&<>"']/g, c => ({
        "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
    })[c]);

    const request = async (url, options) => {
        if (typeof window.api !== "function") {
            throw new Error("The dashboard API helper is not available.");
        }
        const config = options || {};
        return window.api(url, {
            ...config,
            headers: {
                ...(config.headers || {}),
                ...(config.body ? {"Content-Type": "application/json"} : {})
            }
        });
    };

    const section = () => document.getElementById("salaryManagement");

    function message(text, type) {
        const el = document.getElementById("salaryMessage");
        if (!el) return;
        el.textContent = text || "";
        el.className = "salary-message" + (type ? " " + type : "");
    }

    function status(value) {
        const s = String(value || "UNKNOWN").toLowerCase();
        return `<span class="salary-status ${escapeHtml(s)}">${escapeHtml(value || "Unknown")}</span>`;
    }

    function shell() {
        const root = section();
        if (!root) return;
        root.innerHTML = `
          <div class="salary-page">
            <div class="salary-hero">
              <div>
                <div class="salary-eyebrow">People · Compensation</div>
                <h2>Salary &amp; Payslips</h2>
                <p>Manage salary structures, revisions and monthly payslips.</p>
              </div>
              <div class="salary-actions" id="salaryHeaderActions"></div>
            </div>
            <div class="salary-kpis" id="salaryKpis"></div>
            <div class="salary-tabs" id="salaryTabs"></div>
            <div id="salaryContent"></div>
            <div id="salaryMessage" class="salary-message" role="status"></div>
          </div>
          <div class="salary-modal-backdrop" id="salaryModal">
            <div class="salary-modal" role="dialog" aria-modal="true">
              <div class="salary-modal-header">
                <h3 id="salaryModalTitle"></h3>
                <button class="salary-modal-close" type="button" data-salary-close aria-label="Close">&times;</button>
              </div>
              <div id="salaryModalBody"></div>
            </div>
          </div>`;
        root.addEventListener("click", handleClick);
        root.addEventListener("change", handleChange);
        root.addEventListener("submit", handleSubmit);
    }

    function tabs() {
        const items = state.role === "ADMIN"
            ? [["overview", "Overview"], ["structures", "Salary Profiles"], ["revisions", "Revision History"], ["payslips", "Payslip Centre"]]
            : [["overview", "My Salary"], ["revisions", "Revision History"], ["payslips", "My Payslips"]];
        document.getElementById("salaryTabs").innerHTML = items.map(([key, label]) =>
            `<button type="button" class="salary-tab ${state.tab === key ? "active" : ""}" data-salary-tab="${key}">${label}</button>`
        ).join("");
    }

    function kpis() {
        const active = state.structures.find(x => x.active);
        const issued = state.role === "ADMIN"
            ? state.payslips.filter(x => x.status === "ISSUED").length
            : state.employeePayslips.filter(x => x.status === "ISSUED").length;
        const draft = state.payslips.filter(x => x.status === "DRAFT").length;
        const items = state.role === "ADMIN"
            ? [
                ["Employees", state.employees.length, "Employee records"],
                ["Salary profiles", state.structures.length, "Selected employee"],
                ["Issued payslips", issued, "Loaded month"],
                ["Draft payslips", draft, "Awaiting issue"]
              ]
            : [
                ["Current basic", active ? money(active.basicSalary) : "—", "Basic salary"],
                ["Gross earnings", active ? money(Number(active.basicSalary || 0) + Number(active.hra || 0) + Number(active.conveyance || 0) + Number(active.medicalAllowance || 0) + Number(active.specialAllowance || 0) + Number(active.otherEarnings || 0)) : "—", "Current structure"],
                ["Revisions", state.revisions.length, "Salary history"],
                ["Issued payslips", issued, "Available to download"]
              ];
        document.getElementById("salaryKpis").innerHTML = items.map(([label, value, hint]) =>
            `<div class="salary-kpi"><small>${label}</small><strong>${escapeHtml(value)}</strong><span>${hint}</span></div>`
        ).join("");
    }

    async function loadAdmin() {
        state.employees = await request("/api/admin/employees");
        if (!state.selectedEmployee && state.employees.length) {
            state.selectedEmployee = state.employees[0].employeeId;
        }
        if (state.selectedEmployee) await loadAdminEmployee();
        else {
            state.structures = [];
            state.revisions = [];
        }
        await loadAdminPayslips();
    }

    async function loadAdminEmployee() {
        if (!state.selectedEmployee) return;
        const id = encodeURIComponent(state.selectedEmployee);
        const [structures, revisions] = await Promise.all([
            request(`/api/admin/salaries/${id}`),
            request(`/api/admin/salaries/${id}/revisions`)
        ]);
        state.structures = structures || [];
        state.revisions = revisions || [];
    }

    async function loadAdminPayslips() {
        state.payslips = await request(`/api/admin/payslips?year=${state.year}&month=${state.month}`) || [];
    }

    async function loadEmployee() {
        const [structures, revisions, payslips] = await Promise.all([
            request("/api/employee/salary"),
            request("/api/employee/salary/revisions"),
            request("/api/employee/payslips/history")
        ]);
        state.structures = structures || [];
        state.revisions = revisions || [];
        state.employeePayslips = payslips || [];
    }

    async function loadSalaryManagement() {
        if (state.busy) return;
        state.busy = true;
        try {
            state.role = window.currentUserRole === "ADMIN" ? "ADMIN" : "EMPLOYEE";
            if (!state.loaded) shell();
            state.loaded = true;
            message("Loading salary information…");
            if (state.role === "ADMIN") await loadAdmin();
            else await loadEmployee();
            render();
            message("");
        } catch (error) {
            message(error.message || "Unable to load salary information.", "error");
        } finally {
            state.busy = false;
        }
    }

    function render() {
        tabs();
        kpis();
        const actions = document.getElementById("salaryHeaderActions");
        actions.innerHTML = state.role === "ADMIN"
            ? `<button class="salary-btn" type="button" data-salary-action="export-structures">Export structures</button>
               <button class="salary-btn" type="button" data-salary-action="export-revisions">Export revisions</button>
               <button class="salary-btn primary" type="button" data-salary-action="new-payslip">＋ Create payslip</button>`
            : "";
        if (state.tab === "overview") renderOverview();
        if (state.tab === "structures") renderStructures();
        if (state.tab === "revisions") renderRevisions();
        if (state.tab === "payslips") renderPayslips();
    }

    function employeePicker() {
        return `<select class="salary-select" id="salaryEmployeeSelect" name="employeeId">
          ${state.employees.map(e => `<option value="${escapeHtml(e.employeeId)}" ${e.employeeId === state.selectedEmployee ? "selected" : ""}>${escapeHtml(e.name)} · ${escapeHtml(e.employeeId)}</option>`).join("")}
        </select>`;
    }

    function breakdown(structure) {
        if (!structure) return `<div class="salary-empty">No salary structure found. An administrator can create one.</div>`;
        const earnings = [
            ["Basic Salary", structure.basicSalary], ["HRA", structure.hra],
            ["Conveyance", structure.conveyance], ["Medical Allowance", structure.medicalAllowance],
            ["Special Allowance", structure.specialAllowance], ["Other Earnings", structure.otherEarnings]
        ];
        const deductions = [
            ["Provident Fund", structure.providentFund], ["ESI", structure.esi],
            ["Professional Tax", structure.professionalTax], ["TDS", structure.tds],
            ["Other Deductions", structure.otherDeductions]
        ];
        const gross = earnings.reduce((n, x) => n + Number(x[1] || 0), 0);
        const total = deductions.reduce((n, x) => n + Number(x[1] || 0), 0);
        const group = (title, rows) => `<div class="salary-breakdown-group"><h4>${title}</h4>${rows.map(([label, value]) =>
            `<div class="salary-breakdown-row"><span>${label}</span><strong>${money(value)}</strong></div>`
        ).join("")}</div>`;
        return `<div class="salary-breakdown">${group("Earnings", earnings)}${group("Deductions", deductions)}</div>
          <div class="salary-total"><span>Gross ${money(gross)} · Deductions ${money(total)}</span><strong>Net ${money(gross - total)}</strong></div>`;
    }

    function renderOverview() {
        const active = state.structures.find(x => x.active) || state.structures[0];
        const content = document.getElementById("salaryContent");
        if (state.role === "ADMIN") {
            content.innerHTML = `<div class="salary-card">
              <div class="salary-card-heading"><div><h3>Employee salary profile</h3><p>Select an employee to view their current structure.</p></div>${employeePicker()}</div>
              ${active ? `<div class="salary-toolbar">${status(active.active ? "ACTIVE" : active.scheduled ? "SCHEDULED" : "INACTIVE")}<span>Effective from ${escapeHtml(active.effectiveFrom || "—")}</span></div>` : ""}
              ${breakdown(active)}
              <div class="salary-actions" style="margin-top:16px">
                <button class="salary-btn primary" data-salary-action="new-structure" type="button">＋ Add salary structure</button>
                <button class="salary-btn" data-salary-action="new-revision" type="button">Revise salary</button>
              </div>
            </div>`;
        } else {
            content.innerHTML = `<div class="salary-card">
              <div class="salary-card-heading"><div><h3>My salary details</h3><p>Your latest salary structure and component breakdown.</p></div>${active ? status(active.active ? "ACTIVE" : active.scheduled ? "SCHEDULED" : "INACTIVE") : ""}</div>
              ${active ? `<p style="color:var(--text-secondary);font-size:12px">Effective from ${escapeHtml(active.effectiveFrom || "—")}</p>` : ""}
              ${breakdown(active)}
            </div>`;
        }
    }

    function renderStructures() {
        document.getElementById("salaryContent").innerHTML = `
          <div class="salary-card">
            <div class="salary-card-heading"><div><h3>Salary profiles</h3><p>Salary structures for the selected employee.</p></div>${employeePicker()}</div>
            <div class="salary-table-wrap"><table class="salary-table"><thead><tr><th>Effective from</th><th>Basic</th><th>Gross</th><th>Deductions</th><th>Status</th></tr></thead><tbody>
            ${state.structures.map(s => {
                const gross = ["basicSalary","hra","conveyance","medicalAllowance","specialAllowance","otherEarnings"].reduce((n,k)=>n+Number(s[k]||0),0);
                const ded = ["providentFund","esi","professionalTax","tds","otherDeductions"].reduce((n,k)=>n+Number(s[k]||0),0);
                return `<tr><td data-label="Effective from">${escapeHtml(s.effectiveFrom)}</td><td data-label="Basic">${money(s.basicSalary)}</td><td data-label="Gross">${money(gross)}</td><td data-label="Deductions">${money(ded)}</td><td data-label="Status">${status(s.active ? "ACTIVE" : s.scheduled ? "SCHEDULED" : "INACTIVE")}</td></tr>`;
            }).join("") || `<tr><td colspan="5" class="salary-empty">No salary structures found.</td></tr>`}
            </tbody></table></div>
            <div class="salary-actions" style="margin-top:15px"><button class="salary-btn primary" data-salary-action="new-structure" type="button">＋ Add structure</button><button class="salary-btn" data-salary-action="new-revision" type="button">Revise salary</button></div>
          </div>`;
    }

    function renderRevisions() {
        const rows = state.revisions.map(r => `<tr><td data-label="Effective date">${escapeHtml(r.effectiveFrom || "—")}</td><td data-label="Previous basic">${money(r.previousBasicSalary)}</td><td data-label="Revised basic">${money(r.revisedBasicSalary)}</td><td data-label="Reason">${escapeHtml(r.reason || "—")}</td><td data-label="Changed by">${escapeHtml(r.changedBy || "—")}</td></tr>`).join("");
        document.getElementById("salaryContent").innerHTML = `<div class="salary-card">
          <div class="salary-card-heading"><div><h3>Salary revision history</h3><p>Recorded changes to salary components and effective dates.</p></div>${state.role === "ADMIN" ? employeePicker() : ""}</div>
          <div class="salary-table-wrap"><table class="salary-table"><thead><tr><th>Effective date</th><th>Previous basic</th><th>Revised basic</th><th>Reason</th><th>Changed by</th></tr></thead><tbody>${rows || `<tr><td colspan="5" class="salary-empty">No salary revisions recorded.</td></tr>`}</tbody></table></div>
        </div>`;
    }

    function renderPayslips() {
        const rows = (state.role === "ADMIN" ? state.payslips : state.employeePayslips).map(p => `<tr>
          <td data-label="Payslip">${escapeHtml(p.payslipNumber || ("#" + p.id))}</td>
          <td data-label="Month">${escapeHtml(p.salaryMonth)}/${escapeHtml(p.salaryYear)}</td>
          <td data-label="Gross">${money(p.grossSalary)}</td><td data-label="Deductions">${money(p.totalDeductions)}</td><td data-label="Net salary"><strong>${money(p.netSalary)}</strong></td>
          <td data-label="Status">${status(p.status)}</td>
          <td data-label="Actions">${p.status === "ISSUED" ? `<button class="salary-btn" type="button" data-salary-action="download" data-id="${escapeHtml(p.id)}">PDF</button>` : ""}
          ${state.role === "ADMIN" && p.status === "DRAFT" ? `<button class="salary-btn" type="button" data-salary-action="edit" data-id="${escapeHtml(p.id)}">Edit draft</button><button class="salary-btn primary" type="button" data-salary-action="issue" data-id="${escapeHtml(p.id)}">Issue</button>` : ""}
          ${state.role === "ADMIN" && p.status === "ISSUED" ? `<button class="salary-btn" type="button" data-salary-action="void" data-id="${escapeHtml(p.id)}">Void</button><button class="salary-btn" type="button" data-salary-action="correction" data-id="${escapeHtml(p.id)}">Correct</button>` : ""}
          </td></tr>`).join("");
        document.getElementById("salaryContent").innerHTML = `<div class="salary-card">
          <div class="salary-card-heading"><div><h3>${state.role === "ADMIN" ? "Monthly payslip register" : "My payslips"}</h3><p>${state.role === "ADMIN" ? "Prepare, issue and manage manual payslips." : "Download your issued monthly payslips."}</p></div>
          ${state.role === "ADMIN" ? `<div class="salary-toolbar"><select class="salary-select" id="salaryMonth">${Array.from({length:12},(_,i)=>`<option value="${i+1}" ${state.month===i+1?"selected":""}>${new Date(2000,i,1).toLocaleString("en",{month:"long"})}</option>`).join("")}</select><input class="salary-input" id="salaryYear" type="number" min="2000" max="2100" value="${state.year}" style="max-width:110px"></div>` : ""}
          </div>
          <div class="salary-table-wrap"><table class="salary-table"><thead><tr><th>Payslip</th><th>Month</th><th>Gross</th><th>Deductions</th><th>Net salary</th><th>Status</th><th>Actions</th></tr></thead><tbody>${rows || `<tr><td colspan="7" class="salary-empty">No payslips found for this period.</td></tr>`}</tbody></table></div>
        </div>`;
    }

    const components = [
        ["basicSalary","Basic Salary"],["hra","HRA"],["conveyance","Conveyance"],
        ["medicalAllowance","Medical Allowance"],["specialAllowance","Special Allowance"],
        ["otherEarnings","Other Earnings"],["providentFund","Provident Fund"],
        ["esi","ESI"],["professionalTax","Professional Tax"],["tds","TDS"],
        ["otherDeductions","Other Deductions"]
    ];

    function openModal(title, html) {
        document.getElementById("salaryModalTitle").textContent = title;
        document.getElementById("salaryModalBody").innerHTML = html;
        document.getElementById("salaryModal").classList.add("open");
    }

    function closeModal() {
        document.getElementById("salaryModal")?.classList.remove("open");
    }

    function salaryForm(revision) {
        const current = state.structures.find(x => x.active) || {};
        const fields = components.map(([key,label]) => `<div class="salary-field"><label>${label} (₹)</label><input class="salary-input" name="${key}" type="number" min="0" step="0.01" required value="${Number(current[key] || 0)}"></div>`).join("");
        return `<form id="salaryStructureForm">
          <div class="salary-form-grid">
            <div class="salary-field"><label>Effective from</label><input class="salary-input" name="effectiveFrom" type="date" required></div>
            ${fields}
            ${revision ? `<div class="salary-field full"><label>Reason for revision</label><textarea class="salary-textarea" name="reason" required rows="2"></textarea></div>` : ""}
            <div class="salary-field full"><label>Admin remarks</label><textarea class="salary-textarea" name="adminRemarks" rows="2"></textarea></div>
          </div>
          <div class="salary-actions" style="margin-top:18px"><button class="salary-btn primary" type="submit">${revision ? "Save revision" : "Save structure"}</button><button class="salary-btn" type="button" data-salary-close>Cancel</button></div>
        </form>`;
    }

    function payslipForm(payslip = null) {
        const fields = components.map(([key,label]) => `<div class="salary-field"><label>${label} (₹)</label><input class="salary-input" name="${key}" type="number" min="0" step="0.01" required value="${Number(payslip?.[key] ?? 0)}"></div>`).join("");
        const employeeField = payslip
            ? `<div class="salary-field full"><label>Employee</label><input class="salary-input" value="${escapeHtml(payslip.employeeName)} (${escapeHtml(payslip.employeeId)})" disabled><input type="hidden" name="employeeId" value="${escapeHtml(payslip.employeeId)}"><input type="hidden" name="payslipId" value="${escapeHtml(payslip.id)}"></div>`
            : `<div class="salary-field"><label>Employee</label>${employeePicker()}</div>`;
        return `<form id="salaryPayslipForm"><div class="salary-form-grid">
          ${employeeField}
          <div class="salary-field"><label>Month</label><select class="salary-select" name="salaryMonth" required>${Array.from({length:12},(_,i)=>`<option value="${i+1}" ${(payslip?.salaryMonth ?? state.month)===i+1?"selected":""}>${new Date(2000,i,1).toLocaleString("en",{month:"long"})}</option>`).join("")}</select></div>
          <div class="salary-field"><label>Year</label><input class="salary-input" name="salaryYear" type="number" min="2000" max="2100" value="${payslip?.salaryYear ?? state.year}" required></div>
          ${fields}
          <div class="salary-field full"><label>Admin remarks</label><textarea class="salary-textarea" name="adminRemarks" rows="2">${escapeHtml(payslip?.adminRemarks || "")}</textarea></div>
        </div><div class="salary-actions" style="margin-top:18px"><button class="salary-btn primary" type="submit">${payslip ? "Save draft changes" : "Create draft"}</button><button class="salary-btn" type="button" data-salary-close>Cancel</button></div></form>`;
    }

    async function handleClick(event) {
        const tab = event.target.closest("[data-salary-tab]");
        if (tab) {
            state.tab = tab.dataset.salaryTab;
            render();
            return;
        }
        if (event.target.closest("[data-salary-close]")) {
            closeModal();
            return;
        }
        const action = event.target.closest("[data-salary-action]");
        if (!action) return;
        const name = action.dataset.salaryAction;
        const id = action.dataset.id;
        try {
            if (name === "new-structure") openModal("Add salary structure", salaryForm(false));
            if (name === "new-revision") openModal("Revise salary structure", salaryForm(true));
            if (name === "new-payslip") openModal("Create manual payslip draft", payslipForm());
            if (name === "edit") {
                const draft = state.payslips.find(p => String(p.id) === String(id) && p.status === "DRAFT");
                if (!draft) throw new Error("Draft not found or it is no longer editable.");
                openModal("Edit manual payslip draft", payslipForm(draft));
            }
            if (name === "issue") {
                if (!confirm("Issue this payslip? Issued payslips cannot be edited.")) return;
                await request(`/api/admin/payslips/${id}/issue`, {method:"POST"});
                await loadAdminPayslips(); render(); message("Payslip issued.", "success");
            }
            if (name === "void") {
                const reason = prompt("Enter the reason for voiding this payslip:");
                if (!reason || !reason.trim()) return;
                await request(`/api/admin/payslips/${id}/void`, {method:"POST", body:JSON.stringify({reason:reason.trim()})});
                await loadAdminPayslips(); render(); message("Payslip voided.", "success");
            }
            if (name === "correction") {
                const reason = prompt("Enter the reason for creating a corrected payslip:");
                if (!reason || !reason.trim()) return;
                await request(`/api/admin/payslips/${id}/correction`, {method:"POST", body:JSON.stringify({reason:reason.trim()})});
                await loadAdminPayslips(); render(); message("Correction draft created.", "success");
            }
            if (name === "download") {
                const url = state.role === "ADMIN" ? `/api/admin/payslips/${id}/pdf` : `/api/employee/payslips/${id}/pdf`;
                const response = await fetch(url, {credentials:"same-origin"});
                if (!response.ok) throw new Error("Unable to download payslip PDF.");
                const blob = await response.blob();
                const link = document.createElement("a");
                const objectUrl = URL.createObjectURL(blob);
                link.href = objectUrl;

                const disposition = response.headers.get("Content-Disposition") || "";
                const encodedFilename = disposition.match(/filename\*\s*=\s*UTF-8''([^;]+)/i);
                const plainFilename = disposition.match(/filename\s*=\s*"?([^";]+)"?/i);
                let filename = `payslip-${id}.pdf`;

                try {
                    if (encodedFilename) {
                        filename = decodeURIComponent(encodedFilename[1].trim());
                    } else if (plainFilename) {
                        filename = plainFilename[1].trim();
                    }
                } catch (error) {
                    console.warn("Unable to decode payslip filename:", error);
                }

                filename = filename.replaceAll("\\", "_").replaceAll("/", "_").replace(/[:*?"<>|]/g, "_").trim();
                link.download = filename || `payslip-${id}.pdf`;
                document.body.appendChild(link);
                link.click();
                link.remove();
                setTimeout(() => URL.revokeObjectURL(objectUrl), 1000);
            }
            if (name === "export-structures" || name === "export-revisions") {
                const endpoint = name === "export-structures" ? "structures" : "revisions";
                const response = await fetch(`/api/admin/salaries/exports/${endpoint}`, {credentials:"same-origin"});
                if (!response.ok) throw new Error("CSV export failed.");
                const blob = await response.blob();
                const link = document.createElement("a");
                const objectUrl = URL.createObjectURL(blob);
                link.href = objectUrl;
                link.download = `salary-${endpoint}.csv`;
                link.click();
                setTimeout(() => URL.revokeObjectURL(objectUrl), 1000);
            }
        } catch (error) {
            message(error.message || "Action failed.", "error");
        }
    }

    async function handleChange(event) {
        if (event.target.id === "salaryEmployeeSelect") {
            state.selectedEmployee = event.target.value;
            try {
                await loadAdminEmployee();
                kpis();
                if (state.tab === "overview") renderOverview();
                if (state.tab === "structures") renderStructures();
                if (state.tab === "revisions") renderRevisions();
            } catch (error) {
                message(error.message, "error");
            }
        }
        if (event.target.id === "salaryMonth" || event.target.id === "salaryYear") {
            if (event.target.id === "salaryMonth") state.month = Number(event.target.value);
            if (event.target.id === "salaryYear") state.year = Number(event.target.value);
            try {
                await loadAdminPayslips();
                renderPayslips();
                kpis();
            } catch (error) {
                message(error.message, "error");
            }
        }
    }

    async function handleSubmit(event) {
        if (event.target.id !== "salaryStructureForm" && event.target.id !== "salaryPayslipForm") return;
        event.preventDefault();
        const form = event.target;
        const data = Object.fromEntries(new FormData(form).entries());
        components.forEach(([key]) => data[key] = Number(data[key] || 0));
        try {
            if (form.id === "salaryStructureForm") {
                const revision = Boolean(data.reason);
                const employee = encodeURIComponent(state.selectedEmployee);
                if (revision) {
                    const reason = data.reason;
                    delete data.reason;
                    await request(`/api/admin/salaries/${employee}/revisions`, {
                        method:"POST", body:JSON.stringify({salary:data, reason})
                    });
                } else {
                    await request(`/api/admin/salaries/${employee}`, {
                        method:"POST", body:JSON.stringify(data)
                    });
                }
                await loadAdminEmployee();
                closeModal(); render();
                message(revision ? "Salary revision saved." : "Salary structure saved.", "success");
            } else {
                const draftId = data.payslipId;
                const employee = encodeURIComponent(data.employeeId || state.selectedEmployee);
                delete data.employeeId;
                delete data.payslipId;
                data.salaryMonth = Number(data.salaryMonth);
                data.salaryYear = Number(data.salaryYear);
                if (draftId) {
                    await request(`/api/admin/payslips/${draftId}`, {
                        method:"PUT", body:JSON.stringify(data)
                    });
                } else {
                    await request(`/api/admin/payslips/${employee}`, {
                        method:"POST", body:JSON.stringify(data)
                    });
                }
                await loadAdminPayslips();
                closeModal(); state.tab = "payslips"; render();
                message(draftId ? "Payslip draft updated." : "Payslip draft created.", "success");
            }
        } catch (error) {
            const errorMessage = error.message || "Unable to save changes.";
            if (form.id === "salaryPayslipForm" &&
                errorMessage === "A payslip already exists for this employee and month. Use the correction process if needed.") {
                alert(errorMessage);
            } else {
                message(errorMessage, "error");
            }
        }
    }

    window.loadSalaryManagement = loadSalaryManagement;
})();
