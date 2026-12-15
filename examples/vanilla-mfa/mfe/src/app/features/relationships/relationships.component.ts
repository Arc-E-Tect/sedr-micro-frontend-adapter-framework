import { Component, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { RelationshipsService, PersonResponse } from './relationships.service';

interface AddedRelationship {
  from: string;
  type: string;
  to: string;
}

@Component({
  selector: 'app-relationships',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './relationships.component.html',
  styleUrl: './relationships.component.css'
})
export class RelationshipsComponent {
  private readonly service = inject(RelationshipsService);

  // Add Relationship
  protected addForm = { fromFirstName: '', fromLastName: '', toFirstName: '', toLastName: '', type: '' };
  protected addResult = signal<AddedRelationship | null>(null);
  protected addError = signal<string | null>(null);
  protected addLoading = signal(false);

  // Find Relations
  protected findForm = { type: '', lastName: '' };
  protected findResults = signal<PersonResponse[]>([]);
  protected findError = signal<string | null>(null);
  protected findLoading = signal(false);
  protected findDone = signal(false);

  protected isAddFormValid(): boolean {
    const f = this.addForm;
    return !!(f.fromFirstName.trim() && f.fromLastName.trim() && f.toFirstName.trim() && f.toLastName.trim() && f.type.trim());
  }

  protected addRelationship(): void {
    if (!this.isAddFormValid()) return;
    this.addLoading.set(true);
    this.addResult.set(null);
    this.addError.set(null);
    const request = {
      fromFirstName: this.addForm.fromFirstName.trim(),
      fromLastName: this.addForm.fromLastName.trim(),
      toFirstName: this.addForm.toFirstName.trim(),
      toLastName: this.addForm.toLastName.trim(),
      type: this.addForm.type.trim()
    };
    this.service
      .addRelationship(request)
      // Family Ties answers with the ids of both persons, so the confirmation names them as they were entered.
      .then(r => this.addResult.set({
        from: `${request.fromFirstName} ${request.fromLastName}`,
        type: r.type,
        to: `${request.toFirstName} ${request.toLastName}`
      }))
      .catch(err => this.addError.set(err?.error?.message ?? err?.message ?? 'Failed to add relationship'))
      .finally(() => this.addLoading.set(false));
  }

  protected findRelations(): void {
    if (!this.findForm.type.trim() || !this.findForm.lastName.trim()) return;
    this.findLoading.set(true);
    this.findResults.set([]);
    this.findError.set(null);
    this.findDone.set(false);
    this.service
      .findRelations(this.findForm.type.trim(), this.findForm.lastName.trim())
      .then(r => { this.findResults.set(r); this.findDone.set(true); })
      .catch(err => {
        // Family Ties answers 404 when no relations are found: that is an empty result, not a failure.
        if (err instanceof HttpErrorResponse && err.status === 404) {
          this.findDone.set(true);
        } else {
          this.findError.set(err?.error?.message ?? err?.message ?? 'Failed to find relations');
        }
      })
      .finally(() => this.findLoading.set(false));
  }
}
